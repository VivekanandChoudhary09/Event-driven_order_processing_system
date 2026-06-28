package com.example.ledger.api;

import com.example.ledger.domain.EntryType;
import com.example.ledger.domain.LedgerEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEventResponse(
        UUID eventId,
        UUID transactionId,
        String accountId,
        EntryType type,
        BigDecimal amount,
        Instant timestamp,
        String idempotencyKey,
        int entryIndex,
        long accountVersion
) {
    public static LedgerEventResponse from(LedgerEvent event) {
        return new LedgerEventResponse(
                event.eventId(),
                event.transactionId(),
                event.accountId(),
                event.eventType(),
                event.amount(),
                event.occurredAt(),
                event.idempotencyKey(),
                event.entryIndex(),
                event.accountVersion()
        );
    }
}
