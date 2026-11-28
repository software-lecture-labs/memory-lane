package com.memorylane.backend.memory;

import com.memorylane.backend.ownership.OwnershipGuard;
import com.memorylane.backend.ownership.ResourceNotFoundException;
import com.memorylane.backend.photo.PhotoFileCleanup;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.json.JsonMapper;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Memory reads and writes of the session user, each in its own transaction (ADR-0003: the owner
 * always comes from the session, never from the request). Create is idempotent per key; the list
 * filters and pages in SQL; detail and update share one summary query and also return the
 * server-only version the ETag is made from. Updates lock the row first, so ownership (404) is
 * decided before the If-Match tag, and the version cannot change between the check and the write.
 */
@Service
public class MemoryService {
    // Parameter names; the field names are also the columns and the keys of the request hash.
    private static final String OWNER = "owner";
    private static final String MEMORY = "memory";
    private static final String TITLE = "title";
    private static final String DESCRIPTION = "description";
    private static final String CATEGORY = "category";
    private static final String LATITUDE = "latitude";
    private static final String LONGITUDE = "longitude";

    private static final String SUMMARY = """
            SELECT m.*, (SELECT count(*) FROM photos WHERE memory_id = m.id) AS photo_count,
                (SELECT id FROM photos WHERE memory_id = m.id ORDER BY position LIMIT 1) AS cover_photo_id
            FROM memories m WHERE m.owner_id = :owner
            """;
    /** Shared with MemoryMapService: the contract requires the map to use the list's search. */
    static final String FILTER = """
            AND (:category = '' OR m.category = :category)
            AND (:q = '' OR strpos(lower(normalize(m.title) COLLATE memorylane_tr),
                                    lower(normalize(CAST(:q AS text)) COLLATE memorylane_tr)) > 0
                         OR strpos(lower(normalize(coalesce(m.description, '')) COLLATE memorylane_tr),
                                    lower(normalize(CAST(:q AS text)) COLLATE memorylane_tr)) > 0)
            """;

    private final JdbcClient jdbc;
    private final OwnershipGuard guard;
    private final PhotoFileCleanup fileCleanup;
    private static final JsonMapper HASH_JSON = JsonMapper.builder().build();

    public MemoryService(JdbcClient jdbc, OwnershipGuard guard, PhotoFileCleanup fileCleanup) {
        this.jdbc = jdbc;
        this.guard = guard;
        this.fileCleanup = fileCleanup;
    }

    record Summary(UUID id, String title, String description, LocalDate memoryDate, String category,
                   String emotion, MemoryInput.Location location, Instant createdAt, Instant updatedAt,
                   long photoCount, UUID coverPhotoId) {}

    record Page(List<Summary> content, int page, int size, long totalElements, long totalPages,
                boolean hasNext) {}

    record Photo(UUID id, UUID memoryId, String contentType, long sizeBytes, int order,
                 String contentUrl, Instant createdAt) {}

    record Created(Summary summary, List<Photo> photos, boolean replayed) {}

    /** A memory with its photos and the server-only version the detail ETag is made from. */
    record Found(Summary summary, List<Photo> photos, long version) {}

    @Transactional
    public Created create(UUID owner, UUID key, MemoryInput input) {
        String hash = hash(input);
        var inserted = jdbc.sql("""
                INSERT INTO memories (owner_id, client_request_id, client_request_sha256, title,
                    description, memory_date, category, mood, latitude, longitude)
                VALUES (:owner, :key, :hash, :title, :description, :day, :category, :mood, :latitude, :longitude)
                ON CONFLICT (owner_id, client_request_id) DO NOTHING RETURNING id
                """).param(OWNER, owner).param("key", key).param("hash", hash)
                .param(TITLE, input.title()).param(DESCRIPTION, input.description())
                .param("day", input.memoryDate()).param(CATEGORY, input.category()).param("mood", input.emotion())
                .param(LATITUDE, input.location() == null ? null : input.location().latitude())
                .param(LONGITUDE, input.location() == null ? null : input.location().longitude())
                .query(UUID.class).optional();

        // The key of a deleted memory is retired (V6): a late retry must not bring the memory back.
        // Checked after the insert, so a delete that committed while this insert waited on the same
        // key is seen too; the exception rolls the insert back.
        boolean retired = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM retired_request_keys
                               WHERE owner_id = :owner AND scope = 'MEMORY_CREATE' AND request_key = :key)
                """).param(OWNER, owner).param("key", key).query(Boolean.class).single();
        if (retired) throw new IdempotencyKeyRetired();

        return jdbc.sql(SUMMARY + " AND m.client_request_id = :key FOR SHARE OF m")
                .param(OWNER, owner).param("key", key)
                .query((row, number) -> {
                    if (!hash.equals(row.getString("client_request_sha256"))) {
                        throw new IdempotencyConflict();
                    }
                    return summary(row);
                }).optional()
                .map(memory -> new Created(memory, photos(memory.id()), inserted.isEmpty()))
                .orElseThrow(IdempotencyConflict::new);
    }

    /**
     * Deletes the memory and its photo rows and retires its create key, in one transaction (ML-13,
     * ADR-0002). If any step fails, all of them roll back and both the rows and the files stay. The files are not deleted here: a
     * file delete cannot be rolled back, so they are queued and removed only after commit (ML-14).
     */
    @Transactional
    public void delete(UUID owner, UUID memoryId) {
        // Every write starts with the memory lock (ADR-0003): a photo upload running at the same
        // time either finishes first and its photo is deleted here, or waits and then gets 404.
        guard.lockMemory(owner, memoryId);
        List<String> files = jdbc.sql("SELECT storage_key FROM photos WHERE memory_id = :memory")
                .param(MEMORY, memoryId).query(String.class).list();
        fileCleanup.deleteAfterCommit(files);
        // Foreign keys are ON DELETE RESTRICT, so the photos go first (ADR-0002).
        jdbc.sql("DELETE FROM photos WHERE memory_id = :memory").param(MEMORY, memoryId).update();
        // The memory's create key is retired in the same transaction (V6): a late retry gets 409
        // instead of bringing the memory back, and a delete that rolls back retires nothing.
        jdbc.sql("""
                INSERT INTO retired_request_keys (owner_id, scope, request_key)
                SELECT owner_id, 'MEMORY_CREATE', client_request_id FROM memories WHERE id = :memory
                ON CONFLICT DO NOTHING
                """).param(MEMORY, memoryId).update();
        jdbc.sql("DELETE FROM memories WHERE id = :memory").param(MEMORY, memoryId).update();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(UUID owner, int page, int size, String query, String category) {
        long count = filtered("SELECT count(*) FROM memories m WHERE m.owner_id = :owner ", "", owner, query, category)
                .query(Long.class).single();
        long pages = (count + size - 1) / size;
        List<Summary> content = filtered(SUMMARY, " ORDER BY m.memory_date DESC, m.id DESC LIMIT :size OFFSET :offset",
                owner, query, category)
                .param("size", size).param("offset", (long) page * size)
                .query((row, number) -> summary(row)).list();
        return new Page(content, page, size, count, pages, page + 1L < pages);
    }

    /**
     * One memory of {@code owner} with its photos in {@code order ASC}. Missing and foreign memories
     * both throw {@link ResourceNotFoundException#memory()} (ADR-0003). The body and the version are
     * read from one snapshot, so the ETag always describes exactly the body it is sent with.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Found detail(UUID owner, UUID id) {
        guard.requireMemory(owner, id);
        return load(owner, id);
    }

    /**
     * Replaces the writable fields of {@code owner}'s memory if {@code ifMatch} is its current tag
     * (contract, PUT). One transaction: the row is locked first, so a foreign or missing memory is
     * 404 before the tag is looked at and the version cannot change between the check and the
     * write; of two writers with the same tag only the first succeeds, the second gets 412.
     * Photos are not touched. Any refusal writes nothing.
     */
    @Transactional
    public Found update(UUID owner, UUID id, String ifMatch, MemoryInput input) {
        guard.lockMemory(owner, id);
        long version = jdbc.sql("SELECT version FROM memories WHERE id = :id")
                .param("id", id).query(Long.class).single();
        MemoryPrecondition.check(ifMatch, id, version);
        // The version condition repeats the check in the statement itself, so the write can never
        // be unconditional even if the lock above were removed one day.
        int updated = jdbc.sql("""
                UPDATE memories SET title = :title, description = :description, memory_date = :day,
                    category = :category, mood = :mood, latitude = :latitude, longitude = :longitude,
                    version = version + 1, updated_at = now()
                WHERE id = :id AND owner_id = :owner AND version = :version
                """).param(TITLE, input.title()).param(DESCRIPTION, input.description())
                .param("day", input.memoryDate()).param(CATEGORY, input.category()).param("mood", input.emotion())
                .param(LATITUDE, input.location() == null ? null : input.location().latitude())
                .param(LONGITUDE, input.location() == null ? null : input.location().longitude())
                .param("id", id).param(OWNER, owner).param("version", version)
                .update();
        if (updated != 1) throw new MemoryPrecondition.Modified();
        return load(owner, id);
    }

    private Found load(UUID owner, UUID id) {
        record Row(Summary summary, long version) {}
        Row memory = jdbc.sql(SUMMARY + " AND m.id = :id")
                .param(OWNER, owner).param("id", id)
                .query((row, number) -> new Row(summary(row), row.getLong("version")))
                .single();
        return new Found(memory.summary(), photos(id), memory.version());
    }

    private JdbcClient.StatementSpec filtered(String sql, String order, UUID owner, String query, String category) {
        return jdbc.sql(sql + FILTER + order).param(OWNER, owner).param("q", query).param(CATEGORY, category);
    }

    private List<Photo> photos(UUID memoryId) {
        return jdbc.sql("SELECT * FROM photos WHERE memory_id = :id ORDER BY position")
                .param("id", memoryId).query((row, number) -> {
                    UUID id = row.getObject("id", UUID.class);
                    return new Photo(id, memoryId, row.getString("media_type"), row.getLong("size_bytes"),
                            row.getInt("position"), "/api/v1/memories/" + memoryId + "/photos/" + id + "/content",
                            instant(row, "created_at"));
                }).list();
    }

    private static Summary summary(ResultSet row) throws SQLException {
        Double latitude = row.getObject(LATITUDE, Double.class);
        var location = latitude == null ? null : new MemoryInput.Location(latitude, row.getDouble(LONGITUDE));
        return new Summary(row.getObject("id", UUID.class), row.getString(TITLE),
                java.util.Objects.toString(row.getString(DESCRIPTION), ""), row.getObject("memory_date", LocalDate.class),
                row.getString(CATEGORY), row.getString("mood"), location,
                instant(row, "created_at"), instant(row, "updated_at"),
                row.getLong("photo_count"), row.getObject("cover_photo_id", UUID.class));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    static String hash(MemoryInput input) {
        try {
            var bytes = new ByteArrayOutputStream();
            try (JsonGenerator json = HASH_JSON.createGenerator(bytes)) {
                json.writeStartObject();
                json.writeStringProperty(TITLE, input.title());
                json.writeStringProperty(DESCRIPTION, input.description());
                json.writeStringProperty("memoryDate", input.memoryDate().toString());
                json.writeStringProperty(CATEGORY, input.category());
                if (input.emotion() == null) json.writeNullProperty("emotion");
                else json.writeStringProperty("emotion", input.emotion());
                if (input.location() == null) {
                    json.writeNullProperty("location");
                } else {
                    json.writeObjectPropertyStart("location");
                    json.writeName(LATITUDE);
                    json.writeNumber(BigDecimal.valueOf(input.location().latitude()).stripTrailingZeros().toPlainString());
                    json.writeName(LONGITUDE);
                    json.writeNumber(BigDecimal.valueOf(input.location().longitude()).stripTrailingZeros().toPlainString());
                    json.writeEndObject();
                }
                json.writeEndObject();
            }
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    static class IdempotencyConflict extends RuntimeException {}

    /** The Idempotency-Key belonged to a memory that has since been deleted. */
    static class IdempotencyKeyRetired extends RuntimeException {}
}
