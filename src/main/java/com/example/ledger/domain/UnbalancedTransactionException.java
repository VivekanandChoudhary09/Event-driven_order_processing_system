package com.example.ledger.domain;

public class UnbalancedTransactionException extends LedgerException {
    public UnbalancedTransactionException(String message) {
        super(message);
    }
}
