package com.example.ledger.domain;

import com.example.ledger.api.EntryRequest;
import com.example.ledger.api.SubmitTransactionRequest;
import com.example.ledger.api.TransactionResponse;
import com.example.ledger.events.LedgerEventPublisher;
import com.example.ledger.store.LedgerEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class LedgerService {

    private final LedgerEventRepository repository;
    private final LedgerEventPublisher publisher;
    private final Clock clock;
    private final List<String> overdraftAllowedPrefixes;

    public LedgerService(
            LedgerEventRepository repository,
            LedgerEventPublisher publisher,
            Clock clock,
            @Value("${ledger.accounts.overdraft-allowed-prefixes:SYSTEM:}") List<String> overdraftAllowedPrefixes
    ) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
        this.overdraftAllowedPrefixes = overdraftAllowedPrefixes;
    }

    @Transactional
    public TransactionResponse submit(SubmitTransactionRequest request) {
        List<LedgerEvent> existingEvents = repository.findByIdempotencyKey(request.idempotencyKey());
        if (!existingEvents.isEmpty()) {
            return TransactionResponse.replayed(existingEvents);
        }

        validateBalanced(request.entries());
        Set<String> accountIds = collectAccountIds(request.entries());
        Map<String, BigDecimal> currentBalances = repository.currentBalances(accountIds);
        assertNoDoubleSpend(request.entries(), currentBalances);

        Map<String, Long> currentVersions = repository.currentVersions(accountIds);
        List<LedgerEvent> events = toEvents(request, currentVersions);

        try {
            repository.insertAll(events);
        } catch (DuplicateKeyException ex) {
            throw new OptimisticLedgerLockException(
                    "The transaction used a stale account version. Replay the ledger and retry with the same idempotency key."
            );
        }

        publishAfterCommit(events);
        return TransactionResponse.accepted(events);
    }

    private void validateBalanced(List<EntryRequest> entries) {
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;

        for (EntryRequest entry : entries) {
            BigDecimal amount = normalize(entry.amount());
            if (entry.type() == EntryType.DEBIT) {
                debits = debits.add(amount);
            } else {
                credits = credits.add(amount);
            }
        }

        if (debits.signum() == 0 || credits.signum() == 0 || debits.compareTo(credits) != 0) {
            throw new UnbalancedTransactionException("Every transaction must contain matching debit and credit totals.");
        }
    }

    private void assertNoDoubleSpend(List<EntryRequest> entries, Map<String, BigDecimal> currentBalances) {
        Map<String, BigDecimal> projectedBalances = new HashMap<>(currentBalances);

        for (EntryRequest entry : entries) {
            BigDecimal current = projectedBalances.getOrDefault(entry.accountId(), BigDecimal.ZERO);
            projectedBalances.put(entry.accountId(), current.add(entry.type().signed(normalize(entry.amount()))));
        }

        for (Map.Entry<String, BigDecimal> projection : projectedBalances.entrySet()) {
            if (projection.getValue().signum() < 0 && !isOverdraftAllowed(projection.getKey())) {
                throw new InsufficientFundsException("Account " + projection.getKey() + " has insufficient funds.");
            }
        }
    }

    private boolean isOverdraftAllowed(String accountId) {
        return overdraftAllowedPrefixes.stream().anyMatch(accountId::startsWith);
    }

    private List<LedgerEvent> toEvents(SubmitTransactionRequest request, Map<String, Long> currentVersions) {
        UUID transactionId = UUID.randomUUID();
        Instant occurredAt = clock.instant();
        Map<String, Long> nextVersions = new HashMap<>(currentVersions);
        List<LedgerEvent> events = new ArrayList<>();

        for (int i = 0; i < request.entries().size(); i++) {
            EntryRequest entry = request.entries().get(i);
            long nextVersion = nextVersions.getOrDefault(entry.accountId(), 0L) + 1;
            nextVersions.put(entry.accountId(), nextVersion);

            events.add(new LedgerEvent(
                    UUID.randomUUID(),
                    transactionId,
                    entry.accountId(),
                    entry.type(),
                    normalize(entry.amount()),
                    occurredAt,
                    request.idempotencyKey(),
                    i,
                    nextVersion
            ));
        }

        return events;
    }

    private Set<String> collectAccountIds(List<EntryRequest> entries) {
        Set<String> accountIds = new HashSet<>();
        entries.forEach(entry -> accountIds.add(entry.accountId()));
        return accountIds;
    }

    private BigDecimal normalize(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private void publishAfterCommit(List<LedgerEvent> events) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            publisher.publishAll(events);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publisher.publishAll(events);
            }
        });
    }
}
