package com.example.ledger.store;

import com.example.ledger.domain.EntryType;
import com.example.ledger.domain.LedgerEvent;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class LedgerEventRepository {

    private static final RowMapper<LedgerEvent> ROW_MAPPER = new LedgerEventRowMapper();

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public LedgerEventRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<LedgerEvent> findByIdempotencyKey(String idempotencyKey) {
        return jdbcTemplate.query("""
                SELECT event_id, transaction_id, account_id, event_type, amount, occurred_at,
                       idempotency_key, entry_index, account_version
                FROM ledger_events
                WHERE idempotency_key = :idempotencyKey
                ORDER BY entry_index
                """, Map.of("idempotencyKey", idempotencyKey), ROW_MAPPER);
    }

    public List<LedgerEvent> findAllOrdered() {
        return jdbcTemplate.query("""
                SELECT event_id, transaction_id, account_id, event_type, amount, occurred_at,
                       idempotency_key, entry_index, account_version
                FROM ledger_events
                ORDER BY created_at, event_id
                """, ROW_MAPPER);
    }

    public BigDecimal currentBalance(String accountId) {
        return currentBalances(List.of(accountId)).getOrDefault(accountId, BigDecimal.ZERO);
    }

    public Map<String, BigDecimal> currentBalances(Collection<String> accountIds) {
        if (accountIds.isEmpty()) {
            return Map.of();
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT account_id,
                       COALESCE(SUM(CASE event_type
                           WHEN 'CREDIT' THEN amount
                           WHEN 'DEBIT' THEN -amount
                       END), 0) AS balance
                FROM ledger_events
                WHERE account_id IN (:accountIds)
                GROUP BY account_id
                """, Map.of("accountIds", accountIds));

        Map<String, BigDecimal> balances = new HashMap<>();
        for (Map<String, Object> row : rows) {
            balances.put((String) row.get("account_id"), (BigDecimal) row.get("balance"));
        }
        return balances;
    }

    public Map<String, Long> currentVersions(Collection<String> accountIds) {
        if (accountIds.isEmpty()) {
            return Map.of();
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT account_id, COALESCE(MAX(account_version), 0) AS version
                FROM ledger_events
                WHERE account_id IN (:accountIds)
                GROUP BY account_id
                """, Map.of("accountIds", accountIds));

        Map<String, Long> versions = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Number version = (Number) row.get("version");
            versions.put((String) row.get("account_id"), version.longValue());
        }
        return versions;
    }

    public void insertAll(List<LedgerEvent> events) {
        MapSqlParameterSource[] batch = events.stream()
                .map(event -> new MapSqlParameterSource()
                        .addValue("eventId", event.eventId())
                        .addValue("transactionId", event.transactionId())
                        .addValue("accountId", event.accountId())
                        .addValue("eventType", event.eventType().name())
                        .addValue("amount", event.amount())
                        .addValue("occurredAt", Timestamp.from(event.occurredAt()))
                        .addValue("idempotencyKey", event.idempotencyKey())
                        .addValue("entryIndex", event.entryIndex())
                        .addValue("accountVersion", event.accountVersion()))
                .toArray(MapSqlParameterSource[]::new);

        jdbcTemplate.batchUpdate("""
                INSERT INTO ledger_events (
                    event_id, transaction_id, account_id, event_type, amount, occurred_at,
                    idempotency_key, entry_index, account_version
                )
                VALUES (
                    :eventId, :transactionId, :accountId, :eventType, :amount, :occurredAt,
                    :idempotencyKey, :entryIndex, :accountVersion
                )
                """, batch);
    }

    private static final class LedgerEventRowMapper implements RowMapper<LedgerEvent> {
        @Override
        public LedgerEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
            Instant occurredAt = rs.getTimestamp("occurred_at").toInstant();
            return new LedgerEvent(
                    rs.getObject("event_id", java.util.UUID.class),
                    rs.getObject("transaction_id", java.util.UUID.class),
                    rs.getString("account_id"),
                    EntryType.valueOf(rs.getString("event_type")),
                    rs.getBigDecimal("amount"),
                    occurredAt,
                    rs.getString("idempotency_key"),
                    rs.getInt("entry_index"),
                    rs.getLong("account_version")
            );
        }
    }
}
