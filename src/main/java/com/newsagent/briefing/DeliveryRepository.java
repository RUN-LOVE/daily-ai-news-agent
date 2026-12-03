package com.newsagent.briefing;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class DeliveryRepository {

    public record DeliveryState(String runToken, String status) {
    }

    private static final String SELECT = """
            SELECT run_token, status FROM briefing_delivery WHERE briefing_date = ?
            """;

    private static final String UPSERT = """
            INSERT INTO briefing_delivery (
                briefing_date, run_token, language, status, error, attempted_at, sent_at
            ) VALUES (?, ?, ?, ?, ?, ?, NULL)
            ON CONFLICT(briefing_date) DO UPDATE SET
                run_token = excluded.run_token,
                language = excluded.language,
                status = excluded.status,
                error = excluded.error,
                attempted_at = excluded.attempted_at,
                sent_at = CASE WHEN excluded.status = 'SENT'
                               THEN excluded.attempted_at ELSE briefing_delivery.sent_at END
            """;

    private final JdbcTemplate jdbcTemplate;

    public DeliveryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<DeliveryState> findByDate(String date) {
        List<DeliveryState> states = jdbcTemplate.query(SELECT, (resultSet, rowNumber) ->
                new DeliveryState(resultSet.getString("run_token"), resultSet.getString("status")), date);
        return states.stream().findFirst();
    }

    public boolean isDeleted(String date) {
        return findByDate(date)
                .map(state -> "DELETED".equals(state.status()))
                .orElse(false);
    }

    public void save(String date, String runToken, String language, String status, String error) {
        jdbcTemplate.update(UPSERT, date, runToken, language, status, error, Instant.now().toString());
    }
}
