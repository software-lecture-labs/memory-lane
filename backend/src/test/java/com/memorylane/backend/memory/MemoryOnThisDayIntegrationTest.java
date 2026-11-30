package com.memorylane.backend.memory;

import com.memorylane.backend.RequiresDocker;
import com.memorylane.backend.SharedPostgres;
import com.memorylane.backend.TestApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ML-26 acceptance for GET /api/v1/memories/on-this-day against a real PostgreSQL: only the
 * session user's memories from earlier years on the same month and day, nearest year first,
 * 29 February only on 29 February, and the 20-memory limit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@RequiresDocker
class MemoryOnThisDayIntegrationTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Value("${local.server.port}") int port;
    @Autowired JdbcClient jdbc;
    TestApi api;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> SharedPostgres.container().getJdbcUrl());
        registry.add("spring.datasource.username", () -> SharedPostgres.container().getUsername());
        registry.add("spring.datasource.password", () -> SharedPostgres.container().getPassword());
    }

    @BeforeEach
    void client() {
        api = new TestApi(port);
    }

    @Test
    void earlierYearsOnTheSameDayNearestYearFirst() throws Exception {
        TestApi.Login owner = api.registerAndLogin();
        UUID older = memory(owner.userId(), "Üç yıl önce", "2023-11-29");
        UUID newer = memory(owner.userId(), "İki yıl önce", "2024-11-29");
        memory(owner.userId(), "Bu yıl", "2026-11-29");
        memory(owner.userId(), "Bir gün önce", "2025-11-28");
        memory(owner.userId(), "Bir ay sonra", "2025-12-29");
        // The cover is the photo with the lowest position; positions are not renumbered (ML-04).
        UUID cover = photo(newer, 1);
        photo(newer, 2);

        JsonNode result = onThisDay("2026-11-29", owner.token());

        assertEquals("2026-11-29", result.path("date").asString());
        assertEquals(List.of(newer.toString(), older.toString()), ids(result));
        JsonNode first = result.path("content").get(0);
        assertEquals("İki yıl önce", first.path("title").asString());
        assertEquals("2024-11-29", first.path("memoryDate").asString());
        assertEquals(2, first.path("photoCount").asInt());
        assertEquals(cover.toString(), first.path("coverPhotoId").asString());
        JsonNode second = result.path("content").get(1);
        assertEquals(0, second.path("photoCount").asInt());
        assertTrue(second.path("coverPhotoId").isNull());
        assertEquals(20, result.path("limit").asInt());
        assertEquals(2, result.path("returned").asInt());
        assertFalse(result.path("truncated").asBoolean());
    }

    @Test
    void leapDayMatchesOnlyALeapDay() throws Exception {
        TestApi.Login owner = api.registerAndLogin();
        UUID leap = memory(owner.userId(), "Artık gün", "2024-02-29");

        assertEquals(List.of(leap.toString()), ids(onThisDay("2028-02-29", owner.token())));
        assertEquals(List.of(), ids(onThisDay("2027-02-28", owner.token())));
        assertEquals(List.of(), ids(onThisDay("2027-03-01", owner.token())));
    }

    @Test
    void otherAccountsMemoriesNeverAppear() throws Exception {
        TestApi.Login a = api.registerAndLogin();
        TestApi.Login b = api.registerAndLogin();
        memory(a.userId(), "A'nın anısı", "2024-11-29");
        UUID ofB = memory(b.userId(), "B'nin anısı", "2023-11-29");

        assertEquals(List.of(ofB.toString()), ids(onThisDay("2026-11-29", b.token())));
    }

    @Test
    void noMatchIsAnEmptyResult() throws Exception {
        TestApi.Login owner = api.registerAndLogin();
        memory(owner.userId(), "Başka gün", "2024-06-15");

        JsonNode result = onThisDay("2026-11-29", owner.token());

        assertTrue(result.path("content").isArray());
        assertEquals(0, result.path("content").size());
        assertEquals(0, result.path("returned").asInt());
        assertFalse(result.path("truncated").asBoolean());
    }

    @Test
    void moreThanTheLimitIsCutAndReported() throws Exception {
        TestApi.Login owner = api.registerAndLogin();
        // 21 matches, one per year from 2000 to 2020, so 2020 down to 2001 are the expected answer.
        jdbc.sql("""
                INSERT INTO memories (owner_id, client_request_id, client_request_sha256, title, memory_date)
                SELECT :owner, gen_random_uuid(), :hash, 'Yıl ' || (1999 + n), make_date(1999 + n, 11, 29)
                FROM generate_series(1, 21) AS n
                """).param("owner", owner.userId()).param("hash", "a".repeat(64)).update();

        JsonNode result = onThisDay("2026-11-29", owner.token());

        assertEquals(20, result.path("content").size());
        assertEquals(20, result.path("limit").asInt());
        assertEquals(20, result.path("returned").asInt());
        assertTrue(result.path("truncated").asBoolean());
        assertEquals("Yıl 2020", result.path("content").get(0).path("title").asString());
        assertEquals("Yıl 2001", result.path("content").get(19).path("title").asString());
    }

    @Test
    void missingOrInvalidDateIsRefused() throws Exception {
        String token = api.registerAndLogin().token();
        for (String query : List.of("", "?date=", "?date=2026-02-30", "?date=29-11-2026", "?date=0000-11-29")) {
            var response = api.get("/api/v1/memories/on-this-day" + query, token);
            assertEquals(400, response.statusCode(), query);
            assertTrue(response.body().contains("\"INVALID_INPUT\""), response.body());
        }
    }

    @Test
    void pagingAndFilterParametersAreRefused() throws Exception {
        String token = api.registerAndLogin().token();
        for (String extra : List.of("&page=0", "&size=20", "&q=sahil", "&category=TRAVEL")) {
            var response = api.get("/api/v1/memories/on-this-day?date=2026-11-29" + extra, token);
            assertEquals(400, response.statusCode(), extra);
            assertTrue(response.body().contains("\"INVALID_INPUT\""), response.body());
        }
    }

    @Test
    void requestWithoutSessionGets401() throws Exception {
        assertEquals(401, api.get("/api/v1/memories/on-this-day?date=2026-11-29", null).statusCode());
    }

    private JsonNode onThisDay(String date, String token) throws Exception {
        var response = api.get("/api/v1/memories/on-this-day?date=" + date, token);
        assertEquals(200, response.statusCode(), response.body());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""));
        return JSON.readTree(response.body());
    }

    private static List<String> ids(JsonNode result) {
        List<String> ids = new ArrayList<>();
        result.path("content").forEach(memory -> ids.add(memory.path("id").asString()));
        return ids;
    }

    private UUID memory(UUID owner, String title, String date) {
        return jdbc.sql("""
                INSERT INTO memories (owner_id, client_request_id, client_request_sha256, title, memory_date)
                VALUES (:owner, :key, :hash, :title, :day) RETURNING id""")
                .param("owner", owner).param("key", UUID.randomUUID()).param("hash", "a".repeat(64))
                .param("title", title).param("day", LocalDate.parse(date))
                .query(UUID.class).single();
    }

    private UUID photo(UUID memory, int position) {
        return jdbc.sql("""
                INSERT INTO photos (memory_id, client_photo_id, content_sha256, storage_key, media_type, size_bytes, position)
                VALUES (:memory, :key, :hash, :storage, 'image/jpeg', 1000, :position) RETURNING id""")
                .param("memory", memory).param("key", UUID.randomUUID()).param("hash", "b".repeat(64))
                .param("storage", UUID.randomUUID().toString()).param("position", position)
                .query(UUID.class).single();
    }
}
