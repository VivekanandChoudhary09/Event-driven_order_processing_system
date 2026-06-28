package com.example.ledger;

import com.example.ledger.api.EntryRequest;
import com.example.ledger.api.SubmitTransactionRequest;
import com.example.ledger.api.TransactionResponse;
import com.example.ledger.domain.EntryType;
import com.example.ledger.domain.InsufficientFundsException;
import com.example.ledger.domain.LedgerEvent;
import com.example.ledger.domain.LedgerService;
import com.example.ledger.domain.OptimisticLedgerLockException;
import com.example.ledger.domain.UnbalancedTransactionException;
import com.example.ledger.events.LedgerEventPublisher;
import com.example.ledger.store.LedgerEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LedgerServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-28T12:00:00Z"), ZoneOffset.UTC);

    private final LedgerEventRepository repository = mock(LedgerEventRepository.class);
    private final LedgerEventPublisher publisher = mock(LedgerEventPublisher.class);
    private final LedgerService service = new LedgerService(repository, publisher, CLOCK, List.of("SYSTEM:"));

    @Test
    void submitPersistsBalancedEventsAndPublishesThem() {
        SubmitTransactionRequest request = transferRequest("idem-1", "acct-a", "acct-b", "10.00");
        when(repository.findByIdempotencyKey("idem-1")).thenReturn(List.of());
        when(repository.currentBalances(any())).thenReturn(Map.of("acct-a", new BigDecimal("10.00")));
        when(repository.currentVersions(any())).thenReturn(Map.of("acct-a", 7L));

        TransactionResponse response = service.submit(request);

        assertThat(response.status()).isEqualTo("ACCEPTED");
        assertThat(response.events()).hasSize(2);
        assertThat(response.events().get(0).accountVersion()).isEqualTo(8);
        assertThat(response.events().get(1).accountVersion()).isEqualTo(1);
        verify(repository).insertAll(any());
        verify(publisher).publishAll(any());
    }

    @Test
    void submitReturnsExistingEventsForSameIdempotencyKey() {
        LedgerEvent event = new LedgerEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "acct-a",
                EntryType.DEBIT,
                new BigDecimal("3.00"),
                CLOCK.instant(),
                "idem-2",
                0,
                1
        );
        when(repository.findByIdempotencyKey("idem-2")).thenReturn(List.of(event));

        TransactionResponse response = service.submit(transferRequest("idem-2", "acct-a", "acct-b", "3.00"));

        assertThat(response.status()).isEqualTo("REPLAYED");
        assertThat(response.events()).hasSize(1);
        verify(repository, never()).insertAll(any());
        verify(publisher, never()).publishAll(any());
    }

    @Test
    void submitRejectsUnbalancedTransactions() {
        SubmitTransactionRequest request = new SubmitTransactionRequest("idem-3", List.of(
                new EntryRequest("acct-a", EntryType.DEBIT, new BigDecimal("10.00")),
                new EntryRequest("acct-b", EntryType.CREDIT, new BigDecimal("9.99"))
        ));
        when(repository.findByIdempotencyKey("idem-3")).thenReturn(List.of());

        assertThatThrownBy(() -> service.submit(request))
                .isInstanceOf(UnbalancedTransactionException.class);
    }

    @Test
    void submitRejectsDoubleSpend() {
        SubmitTransactionRequest request = transferRequest("idem-4", "acct-a", "acct-b", "10.00");
        when(repository.findByIdempotencyKey("idem-4")).thenReturn(List.of());
        when(repository.currentBalances(any())).thenReturn(Map.of("acct-a", new BigDecimal("9.99")));

        assertThatThrownBy(() -> service.submit(request))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void submitConvertsVersionConflictToOptimisticLockError() {
        SubmitTransactionRequest request = transferRequest("idem-5", "acct-a", "acct-b", "10.00");
        when(repository.findByIdempotencyKey("idem-5")).thenReturn(List.of());
        when(repository.currentBalances(any())).thenReturn(Map.of("acct-a", new BigDecimal("20.00")));
        when(repository.currentVersions(any())).thenReturn(Map.of("acct-a", 1L));
        doThrow(new DuplicateKeyException("uq_ledger_events_account_version")).when(repository).insertAll(any());

        assertThatThrownBy(() -> service.submit(request))
                .isInstanceOf(OptimisticLedgerLockException.class);
    }

    private SubmitTransactionRequest transferRequest(String idempotencyKey, String from, String to, String amount) {
        return new SubmitTransactionRequest(idempotencyKey, List.of(
                new EntryRequest(from, EntryType.DEBIT, new BigDecimal(amount)),
                new EntryRequest(to, EntryType.CREDIT, new BigDecimal(amount))
        ));
    }
}
