package com.example.ledger.api;

import java.math.BigDecimal;
import java.time.Instant;

public record BalanceResponse(
        String accountId,
        BigDecimal balance,
        String source,
        Instant asOf
) {
}
