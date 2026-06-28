package com.example.ledger.api;

import com.example.ledger.domain.LedgerEvent;

import java.util.List;
import java.util.UUID;

public record TransactionResponse(
        UUID transactionId,
        String idempotencyKey,
        String status,
        List<LedgerEventResponse> events
) {
    public static TransactionResponse accepted(List<LedgerEvent> events) {
        return from("ACCEPTED", events);
    }

    public static TransactionResponse replayed(List<LedgerEvent> events) {
        return from("REPLAYED", events);
    }

    private static TransactionResponse from(String status, List<LedgerEvent> events) {
        UUID transactionId = events.isEmpty() ? null : events.getFirst().transactionId();
        String idempotencyKey = events.isEmpty() ? null : events.getFirst().idempotencyKey();
        return new TransactionResponse(
                transactionId,
                idempotencyKey,
                status,
                events.stream().map(LedgerEventResponse::from).toList()
        );
    }
}
