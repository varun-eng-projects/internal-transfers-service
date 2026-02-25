# Internal Transfers Service

Small Spring Boot service that supports:

- Creating accounts
- Querying account balances
- Submitting internal transfers between accounts
- Idempotent transfer retries via `Idempotency-Key` header
- Double-entry ledger for full audit trail

## Prerequisites

- Java 21+
- Maven 3.9+
- MySQL 8.x running locally (or via Docker)

## Quickstart

### 1. Start MySQL

```bash
docker compose up -d
```

### 2. Initialize the schema (first time only)

```bash
mysql -u et_user -pet_password -h 127.0.0.1 -P 3306 payment_processing < src/main/resources/db/init.sql
```

### 3. Run the app

```bash
mvn spring-boot:run
```

### 4. Try it out

```bash
# Create accounts
curl -i -X POST http://localhost:8080/accounts \
  -H 'Content-Type: application/json' \
  -d '{"account_id":123,"initial_balance":"100.23344"}'

curl -i -X POST http://localhost:8080/accounts \
  -H 'Content-Type: application/json' \
  -d '{"account_id":456,"initial_balance":"0.00000"}'

# Submit a transfer
curl -i -X POST http://localhost:8080/transactions \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: txn-001' \
  -d '{"source_account_id":123,"destination_account_id":456,"amount":"10.00000"}'

# Query balances
curl -s http://localhost:8080/accounts/123
curl -s http://localhost:8080/accounts/456
```

## Configuration

The app reads DB settings from environment variables (with local defaults):

- `DB_URL` (default `jdbc:mysql://localhost:3306/payment_processing`)
- `DB_USER` (default `et_user`)
- `DB_PASSWORD` (default `et_password`)

## Database Schema

Schema is managed manually — Flyway is disabled in production. Run `src/main/resources/db/init.sql` against a fresh database to create all tables. See `init.sql` for full column definitions, constraints, and indexes.

| Table | Purpose |
| --- | --- |
| `accounts` | Stores account balances with a `CHECK (balance >= 0)` safety net |
| `transfer_transactions` | Records each transfer with idempotency key (unique per source account) |
| `ledger_entries` | Append-only double-entry ledger — every transfer creates one DEBIT and one CREDIT entry with balance-after snapshots |

## API

| Method | Path | Description | Status |
| --- | --- | --- | --- |
| `POST` | `/accounts` | Create an account | `201 Created` |
| `GET` | `/accounts/{id}` | Query account balance | `200 OK` |
| `POST` | `/transactions` | Submit a transfer | `201 Created` |

### Idempotency

Pass an `Idempotency-Key` header on `POST /transactions` to safely retry without double-posting. Same key + same payload = idempotent (no-op). Same key + different payload = `409 Conflict`.

### Error Codes

| Status | Error Code | When |
| --- | --- | --- |
| `400` | `INVALID_TRANSFER` | Self-transfer, invalid amount, bad idempotency key |
| `400` | `VALIDATION_FAILED` | Missing/invalid JSON fields |
| `404` | `ACCOUNT_NOT_FOUND` | Account does not exist |
| `409` | `ACCOUNT_ALREADY_EXISTS` | Duplicate account creation |
| `409` | `IDEMPOTENCY_KEY_CONFLICT` | Key reused with different payload |
| `422` | `INSUFFICIENT_FUNDS` | Source balance too low |

## Architecture Notes

- All amounts stored as `DECIMAL(19,5)` — max 5 fractional digits.
- Transfers are atomic: pessimistic row locks on both accounts, ordered by ID to prevent deadlocks.
- Each transfer produces two immutable ledger entries (DEBIT on source, CREDIT on destination) with balance-after snapshots. The ledger maintains the double-entry invariant: `sum(DEBIT amounts) = sum(CREDIT amounts)` across all entries.
- In-memory Caffeine cache (10K entries, 1hr TTL) provides fast-path idempotency checks without DB round-trips.

## Assumptions

- **Single currency** — all accounts use the same currency; no exchange rate logic.
- **No authentication/authorization** — endpoints are open; security is assumed to be handled by an API gateway or infrastructure layer.
- **Account IDs are client-provided** — the caller supplies the `account_id` (positive `BIGINT`); the system does not auto-generate them.
- **Amounts use at most 5 decimal places** — values with more precision are rejected (`400 Bad Request`), not silently rounded.
- **Balances cannot go negative** — enforced at both application level (pre-check) and DB level (`CHECK` constraint).
- **Idempotency is scoped per source account** — the same `Idempotency-Key` may be used by different source accounts without conflict.
- **Pessimistic locking for correctness over throughput** — row-level `SELECT FOR UPDATE` serializes concurrent transfers on the same accounts. This favors correctness in a financial system over raw throughput.
- **Ledger entries are append-only** — no updates or deletes; the ledger serves as an immutable audit trail.

## Running Tests

```bash
mvn test
```

Tests use an in-memory H2 database in MySQL compatibility mode (Flyway enabled for tests only).

### Test Coverage (31 tests)

#### Happy Path

- End-to-end create → query → transfer → verify balances
- Transfer exact full balance (drain account to zero)
- Multiple sequential transfers with running balance verification

#### Account Validation (7 tests)

- Duplicate account returns `409`
- Null/missing `account_id` or `initial_balance` returns `400`
- Negative balance, zero/negative account ID returns `400`
- Malformed JSON returns `400`
- Non-existent account returns `404`

#### Transfer Validation (6 tests)

- Self-transfer (same source and destination) returns `400`
- Excessive decimal places (> 5 digits) returns `400`
- Zero amount returns `400`
- Missing fields returns `400`
- Non-existent source or destination returns `404`
- Insufficient funds returns `422`

#### Idempotency (4 tests)

- Retry with same key + same payload succeeds without double-posting
- Same key + different payload returns `409 Conflict`
- Blank idempotency key returns `400`
- Key exceeding 128 characters returns `400`

#### Ledger Integrity (2 tests)

- Transfer creates exactly 2 ledger entries (DEBIT + CREDIT) with correct amounts and balance snapshots
- Idempotent retry does not duplicate ledger entries

#### Error Response Structure (1 test)

- Error responses contain structured JSON body (`error`, `message`, `details`)

#### Concurrency (4 tests)

- Multi-threaded transfers against the same account pair (H2)
- Multi-threaded transfers against a real MySQL container via Testcontainers (auto-skipped without Docker)

## Build

```bash
mvn clean package
java -jar target/internal-transfers-0.0.1-SNAPSHOT.jar
```
