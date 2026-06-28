CREATE TABLE ledger_events (
    event_id UUID PRIMARY KEY,
    transaction_id UUID NOT NULL,
    account_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(16) NOT NULL CHECK (event_type IN ('DEBIT', 'CREDIT')),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    occurred_at TIMESTAMPTZ NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    entry_index INTEGER NOT NULL CHECK (entry_index >= 0),
    account_version BIGINT NOT NULL CHECK (account_version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_ledger_events_idempotency_entry UNIQUE (idempotency_key, entry_index),
    CONSTRAINT uq_ledger_events_account_version UNIQUE (account_id, account_version)
);

CREATE INDEX idx_ledger_events_idempotency_key ON ledger_events (idempotency_key);
CREATE INDEX idx_ledger_events_transaction_id ON ledger_events (transaction_id);
CREATE INDEX idx_ledger_events_account_id_version ON ledger_events (account_id, account_version);
CREATE INDEX idx_ledger_events_created_at ON ledger_events (created_at, event_id);

CREATE OR REPLACE FUNCTION reject_ledger_events_mutation()
RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_events is append-only; % is not allowed', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_events_append_only_update
BEFORE UPDATE ON ledger_events
FOR EACH ROW EXECUTE FUNCTION reject_ledger_events_mutation();

CREATE TRIGGER ledger_events_append_only_delete
BEFORE DELETE ON ledger_events
FOR EACH ROW EXECUTE FUNCTION reject_ledger_events_mutation();
