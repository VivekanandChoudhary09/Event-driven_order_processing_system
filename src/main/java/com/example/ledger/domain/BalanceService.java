package com.example.ledger.domain;

import com.example.ledger.api.BalanceResponse;
import com.example.ledger.projection.BalanceProjection;
import com.example.ledger.store.LedgerEventRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;

@Service
public class BalanceService {

    private final LedgerEventRepository repository;
    private final BalanceProjection projection;
    private final Clock clock;

    public BalanceService(LedgerEventRepository repository, BalanceProjection projection, Clock clock) {
        this.repository = repository;
        this.projection = projection;
        this.clock = clock;
    }

    public BalanceResponse getBalance(String accountId) {
        BigDecimal cached = projection.findCached(accountId);
        if (cached != null) {
            return new BalanceResponse(accountId, cached, "redis-projection", clock.instant());
        }

        BigDecimal replayed = repository.currentBalance(accountId);
        projection.write(accountId, replayed);
        return new BalanceResponse(accountId, replayed, "postgres-replay", clock.instant());
    }
}
