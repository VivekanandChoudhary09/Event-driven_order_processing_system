package com.example.ledger.domain;

public class OptimisticLedgerLockException extends LedgerException {
    public OptimisticLedgerLockException(String message) {
        super(message);
    }
}
