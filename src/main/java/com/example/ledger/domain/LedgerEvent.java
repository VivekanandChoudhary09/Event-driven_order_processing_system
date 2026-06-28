package com.example.ledger.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEvent(
        UUID eventId,
        UUID transactionId,
        String accountId,
        EntryType eventType,
        BigDecimal amount,
        Instant occurredAt,
        String idempotencyKey,
        int entryIndex,
        long accountVersion
) {
}
