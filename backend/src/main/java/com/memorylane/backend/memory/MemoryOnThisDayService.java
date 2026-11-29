package com.memorylane.backend.memory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Memories of the session user from earlier years on the same month and day as the given date
 * (ML-26, contract "Tarihte Bugün"). The date comes from the client's local calendar, so the
 * server never decides what "today" is. A 29 February memory only matches a 29 February date.
 * Owner and match are applied in SQL before the limit; items use the list's summary shape.
 */
@Service
public class MemoryOnThisDayService {
    /** Contract: at most 20 memories; the rest is reported as truncated. */
    static final int LIMIT = 20;

    private final JdbcClient jdbc;

    public MemoryOnThisDayService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Result(LocalDate date, List<MemoryService.Summary> content, int limit, int returned,
                  boolean truncated) {}

    @Transactional(readOnly = true)
    public Result memories(UUID owner, LocalDate date) {
        // One row more than the limit tells whether anything was left out, without a second count query.
        List<MemoryService.Summary> found = jdbc.sql(MemoryService.SUMMARY + """
                AND EXTRACT(MONTH FROM m.memory_date) = :month
                AND EXTRACT(DAY FROM m.memory_date) = :day
                AND m.memory_date < make_date(:year, 1, 1)
                ORDER BY m.memory_date DESC, m.id DESC
                LIMIT :limit
                """)
                .param("owner", owner).param("month", date.getMonthValue()).param("day", date.getDayOfMonth())
                .param("year", date.getYear()).param("limit", LIMIT + 1)
                .query((row, number) -> MemoryService.summary(row)).list();
        boolean truncated = found.size() > LIMIT;
        List<MemoryService.Summary> content = truncated ? found.subList(0, LIMIT) : found;
        return new Result(date, content, LIMIT, content.size(), truncated);
    }
}
