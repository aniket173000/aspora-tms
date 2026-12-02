# Transaction Management System (TMS)

Spring Boot 3.4 + JdbcTemplate + MySQL. Moves money between accounts (TRANSFER) and in/out of the
system (DEPOSIT / WITHDRAWAL), with validation rules, a status lifecycle, a double-entry ledger and
DB-level locking for concurrency.

## Setup and run
Needs MySQL 8 on `localhost:3306` (user `root`, no password) and JDK 21+.
```
mvn spring-boot:run      # app on http://localhost:8090, creates tables in the `aspora` DB on startup
mvn test                 # 21 integration tests over real HTTP against the `aspora_test` DB (auto-created)
```
Postgres: `mvn spring-boot:run -Dspring-boot.run.profiles=postgres`. Limits live in `application.properties`
(`tms.limit.min` / `tms.limit.max`).

**Postman:** import `postman/aspora-tms.postman_collection.json` and run it with the Collection Runner.
It creates its own users/accounts, chains ids through collection variables, and asserts the expected
status code on all 45 requests (happy path, rule failures, bad input, ownership, idempotency, admin, users).

## API
Every call carries the logged-in user in the `X-User-Id` header (stands in for an auth token).

| Method | Path | Notes |
|---|---|---|
| POST | `/api/users` | `{name, email, phone}` |
| POST | `/api/accounts` | opens an account for the caller, balance 0 |
| GET | `/api/accounts/{id}` | owner only |
| GET | `/api/accounts/{id}/ledger` | statement: DEBIT/CREDIT lines with balance after; owner only |
| POST | `/api/transactions` | `{type, sourceAccountId, destinationAccountId, amount}` + `Idempotency-Key` header |
| GET | `/api/transactions/{id}` | visible to the owner of either account |
| GET | `/api/transactions?accountId=` | history of one account; owner only |
| POST | `/api/admin/transactions/expire-pending` | fails transactions stuck in PENDING > 5 min (`tms.pending.timeout-minutes`) |

`POST /api/transactions` returns **201** when COMPLETED, **422** when FAILED (body has `failureReason`),
**400** bad input, **403** not your account, **404** unknown account, **409** idempotency key reused for a
different payment or the original is still in flight.

```bash
curl -XPOST localhost:8090/api/transactions -H 'Content-Type: application/json' -H 'X-User-Id: <alice>' \
  -H 'Idempotency-Key: rent-dec-2026' \
  -d '{"type":"TRANSFER","sourceAccountId":"<aliceAcc>","destinationAccountId":"<bobAcc>","amount":120}'
```

## Design

```
Controller -> TransactionService -> TransactionHandlerRegistry -> TransactionHandler (Transfer/Deposit/Withdrawal)
                     |                    TransactionExecutor -> ValidationRule list (AmountLimit, SufficientBalance)
                     v                                         -> Repositories (JdbcTemplate) -> MySQL
               AccountService
```
Packages by feature: `user`, `account` (Account, LedgerEntry), `transaction` (handler, validation, service), `common`.

**Patterns**
- **Strategy - `TransactionHandler`**: each type knows which accounts it needs, who must own them, and how
  money moves. Adding a type (e.g. REFUND) = one new `@Component`; no existing class changes.
- **Map-based factory - `TransactionHandlerRegistry`**: Spring injects all handlers, indexed by type. No `switch`.
- **Rule list - `ValidationRule`**: every rule bean runs for every transaction. A new rule (e.g. daily limit)
  = one new `@Component`.

**Flow of one transaction**
1. Handler checks the request shape (400). Both accounts must exist (404). The caller must own the account
   money leaves (transfer/withdrawal) or lands in (deposit) - you can send to anyone, only from your own (403).
2. Idempotency: if this user already sent this `Idempotency-Key`, the original transaction is returned
   (same body, same status code) and no money moves. Same key with a different payment -> 409; original
   still PENDING -> 409 "retry shortly". A FAILED result replays as FAILED - a new attempt needs a new key.
3. A `PENDING` row is committed on its own, so the attempt is recorded no matter what happens next. The
   unique key `(initiated_by, idempotency_key)` makes this insert the real guard: if two retries race past
   the lookup, only one insert wins and the other replays the winner.
4. `TransactionExecutor` runs ONE DB transaction: lock accounts -> run rules -> debit/credit -> write the
   DEBIT and CREDIT ledger lines -> mark `COMPLETED`. Any exception rolls all of it back together.
5. On a rule failure the record goes `PENDING -> FAILED` with the reason (422); on an unexpected error it is
   marked FAILED with `System error: ...` and the error surfaces as 500. Every failure is logged with
   transaction id, type, user, accounts, amount and reason. Requests rejected in step 1 (400/403/404) never
   get a record, so they are logged as `Rejected ...` with the same context.

**Status lifecycle**: `PENDING -> COMPLETED | FAILED`, both final. Enforced in `TransactionStatus.canMoveTo`
and again in SQL (`UPDATE ... WHERE status = 'PENDING'`).

**Stuck PENDING cleanup** (`POST /api/admin/transactions/expire-pending`)
- A row stays PENDING only if the process died between step 3 and step 5. Money moves in the same commit
  as COMPLETED, so a stuck PENDING row never moved money: marking it FAILED is enough, nothing to refund.
- Safety check: if a PENDING row somehow has ledger lines, it is left alone and returned in `needsReview`.
- Marking FAILED uses `WHERE status = 'PENDING'`, so a row that finished meanwhile is skipped. The other way
  round, if the original request wakes up after the cleanup, its COMPLETED update matches 0 rows and the
  whole money transaction rolls back - money can never move on a transaction the cleanup already failed.
- After cleanup, a client retry with the same Idempotency-Key gets the FAILED result instead of 409.
- Handles up to 500 rows per call; call it from a scheduler/cron in production (and protect it with admin auth).

**Concurrency**
- `SELECT ... FOR UPDATE` row locks, so balances are read and checked *after* taking the lock (no check-then-act race).
- Accounts are always locked in sorted id order, so A->B and B->A can't deadlock.
- Locks live in the DB, so it stays correct with many app instances; only the two accounts involved are
  locked, so unrelated transfers run in parallel.
- `transactions` has no FK to `accounts` on purpose: MySQL's FK check share-locks both account rows in column
  order and broke the sorted lock order (the opposite-direction test caught this as real deadlocks).
- DB backstop: `CHECK (balance >= 0)`.

**Money**: `BigDecimal` / `DECIMAL(19,2)`, compared with `compareTo`; amounts with more than 2 decimals are rejected.

## Tests (`mvn test`)
| Test | Proves |
|---|---|
| transfer moves money, writes DEBIT + CREDIT lines | core flow, ledger |
| insufficient balance -> FAILED, nothing moves, record retrievable | validation, lifecycle |
| amount above max / below min -> FAILED | limits |
| deposit + withdrawal + over-withdrawal | extensibility |
| 50 parallel transfers of 10 from 300 -> exactly 30 succeed, balance 0 | no race conditions |
| 40 A->B + 40 B->A in parallel -> all succeed, totals unchanged | no deadlocks |
| failure injected after the debit -> balances, ledger untouched, FAILED | atomicity |
| cannot transfer/withdraw from or deposit into someone else's account; cannot read it | ownership |
| same key twice -> same transaction, debited once; keys are per user | idempotency |
| same key, different amount -> 409 | idempotency misuse |
| FAILED replays as FAILED even after top-up; new key succeeds | idempotency semantics |
| 20 parallel requests with one key -> money moves once, others 409 / same id | idempotency under races |
| same account, missing ids, negative, 3 decimals, unknown type, missing headers, oversized key, unknown account | input validation |
| PENDING > 5 min -> FAILED, 1-min-old PENDING untouched, balances unchanged, rerun is a no-op | stuck cleanup |
| retry with the stuck key: 409 before cleanup, FAILED replay after | cleanup + idempotency |
| original request finishing after cleanup -> rejected, no money moved | cleanup race |
| PENDING row with ledger lines -> reported in needsReview, not touched | cleanup safety |

## Known limits / next steps
- The cleanup endpoint is triggered manually; production would call it on a schedule and require admin auth.
- Real authentication instead of the `X-User-Id` header.
- Indexes on `transactions(source_account_id)`, `(destination_account_id)` and `(status, created_at)` for history
  and cleanup queries at scale. Left out because `schema.sql` is shared by MySQL and Postgres and neither inline
  `INDEX` nor `CREATE INDEX IF NOT EXISTS` works on both; a migration tool (Flyway) would own this.
- New transaction types need an enum constant in `TransactionType` plus the handler bean.
