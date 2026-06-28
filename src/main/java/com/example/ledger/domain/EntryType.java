package com.example.ledger.domain;

import java.math.BigDecimal;

public enum EntryType {
    DEBIT {
        @Override
        public BigDecimal signed(BigDecimal amount) {
            return amount.negate();
        }
    },
    CREDIT {
        @Override
        public BigDecimal signed(BigDecimal amount) {
            return amount;
        }
    };

    public abstract BigDecimal signed(BigDecimal amount);
}
