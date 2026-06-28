# Event-Sourced Double-Entry Ledger

Spring Boot REST API for a banking-style ledger where every transaction is stored as immutable append-only events. PostgreSQL is the event store, Kafka carries committed events to a projection consumer, and Redis caches balances derived from replay.

## Architecture

- `POST /api/transactions` accepts a multi-leg double-entry transaction.
- Every request has an `idempotencyKey`; resubmitting the same key returns the stored events.
- Every leg is inserted into `ledger_events`; the table rejects `UPDATE` and `DELETE`.
- Debit totals must exactly match credit totals.
- Balances are derived by replaying events. Redis is only a projection cache.
- Kafka topic `ledger.events` receives committed ledger events after the database transaction commits.
- Optimistic locking uses insert-only account versions: `UNIQUE(account_id, account_version)`. If two debits race from the same replayed state, one insert wins and the other gets `409 Conflict`.

For this sample, `CREDIT` increases an account balance and `DEBIT` decreases it. Accounts whose id starts with `SYSTEM:` may go negative so you can model settlement, cash, or equity offset accounts without disabling overdraft checks for customer accounts.

## Run

Build the jar:

```bash
mvn -q package
```

Start infrastructure and the API:

```bash
docker compose up -d --build
```

The API listens on `http://localhost:8080`.

## Example

Seed a customer account from a system settlement account:

```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "seed-alice-001",
    "entries": [
      { "accountId": "SYSTEM:SETTLEMENT", "type": "DEBIT", "amount": 100.00 },
      { "accountId": "alice", "type": "CREDIT", "amount": 100.00 }
    ]
  }'
```

Transfer between customers:

```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "alice-to-bob-001",
    "entries": [
      { "accountId": "alice", "type": "DEBIT", "amount": 25.00 },
      { "accountId": "bob", "type": "CREDIT", "amount": 25.00 }
    ]
  }'
```

Read a projected balance:

```bash
curl http://localhost:8080/api/accounts/alice/balance
```

## Key Files

- `src/main/resources/db/migration/V1__create_ledger_events.sql` creates the append-only event store.
- `src/main/java/com/example/ledger/domain/LedgerService.java` validates double entry, idempotency, double-spend checks, and optimistic account versions.
- `src/main/java/com/example/ledger/projection/BalanceProjectionConsumer.java` rebuilds and updates the Redis balance projection.
- `docker-compose.yml` runs PostgreSQL, Kafka, Redis, and the app.
