# Implementation Notes

Decisions, testing approach and known limitations. The answers to the assignment questions are in [QUESTIONS.md](QUESTIONS.md).

## Running

```sh
./mvnw test           # unit, endpoint and concurrency tests (65)
./mvnw clean verify   # the above, then the integration tests (2) and the 80% coverage gate
```

- **JDK 17 or 21.** Quarkus 3.13 doesn't start on JDK 25.
- **Docker 25 or newer.** Tests use Dev Services, which starts a throwaway PostgreSQL, so the README's database isn't needed. Testcontainers is pinned to Docker API 1.44 (`docker.api.version` in `pom.xml`), because Docker Engine 29 rejects its older default.
- **CI:** `.github/workflows/ci.yml` runs `clean verify` on every pull request and every push to `main`, and uploads the coverage report.
- **Health:** `/q/health/live` and `/q/health/ready`. Readiness includes a database check.

## What was implemented

| Task | Where |
|---|---|
| Location lookup | `location/LocationGateway` |
| Store: legacy sync only after commit | `stores/StoreChangedEvent`, `LegacyStoreSyncObserver` |
| Warehouse: create, get, archive, replace | `warehouses/domain/usecases`, `warehouses/adapters` |
| Bonus: warehouse fulfilment of products per store | `fulfilment/` |
| Concurrency safety | `common/DatabaseLocks`, `WarehouseRepository`, `import.sql`, `@Version` |
| Error handling, logging, health checks | `common/`, `quarkus-smallrye-health` |

**Store: legacy sync after commit.** `StoreResource` fires a `StoreChangedEvent`, and `LegacyStoreSyncObserver` handles it with `@Observes(during = AFTER_SUCCESS)`. The legacy system is called only after a successful commit; on rollback nothing is sent. A legacy failure is logged and doesn't affect the already committed change.

**Bugs fixed in existing code:**
- PUT and PATCH sent the request body, not the saved store, to the legacy system.
- PATCH checked the wrong object's fields and required `name`.
- A duplicate store or product name returned 500; it now returns 409.
- The legacy gateway swallowed its own failures (`printStackTrace`), and it crashed on store names shorter than 3 characters.
- Two identical catch-all `ErrorMapper` classes existed, one of them dead code. They're merged into `GlobalExceptionMapper`.

## Key decisions

- **Location capacity** is the total capacity of all *active* warehouses at the location. A warehouse's stock must also fit its own capacity.
- **Business unit codes** must be unique among *active* warehouses only. Archived warehouses keep their code for history.
- **Replacement** archives the old warehouse and creates the new one in one transaction. The old warehouse doesn't count against the location's limits, and the replacement may move to a different location.
- **`/warehouse/{id}`** uses the database id, as the provided integration test does (`DELETE /warehouse/1`).
- **Fulfilment** refers to warehouses by business unit code, so assignments carry over to a replacement.
- **Status codes:** 400 for validation errors, 404 for not found, 409 for conflicts (duplicates, broken limits, concurrent updates), 503 for a lock timeout. Every error uses one JSON format.
- **201 on create:** the interface generated from OpenAPI can't return 201, so `WarehouseCreatedStatusFilter` sets it.

## Concurrency

Each rule reads the current state, checks it, then writes. Without protection, two concurrent requests could both pass the check. Three mechanisms close this:

| Mechanism | Protects | What the losing request gets |
|---|---|---|
| Partial unique index (one active warehouse per code) | Duplicate active codes, from any code path | 409 |
| Database locks: warehouse row (`FOR UPDATE`) and location (advisory lock) | Replace or archive of the same warehouse; per-location and per-warehouse limits | Waits, then 404, 400 or 409 against the committed state |
| Optimistic locking (`@Version`) on Store and Product | Lost updates between concurrent edits | 409 |

- **Lock order:** always location → store → warehouse, to avoid deadlocks.
- **Lock timeout:** a wait is capped at 5 seconds, after which the request gets 503 with `Retry-After`.
- **Considered and rejected: `synchronized` with a mutex per warehouse number.** The lock is released before `@Transactional` commits, so the race remains. It also protects a single JVM only.

## Testing

**Unit tests** need no framework or database; the use cases run against an in-memory fake store. **Endpoint tests** (`@QuarkusTest`) send real HTTP requests to a real PostgreSQL. **Concurrency tests** hold a lock in a background transaction and check that a competing request waits, then fails correctly, without relying on timing.

| Test class | Type | Positive | Negative and error |
|---|---|---|---|
| `CreateWarehouseUseCaseTest` (10) | Unit | Valid create; reuse an archived code; capacity exactly at the limit | Duplicate code, unknown location, location full, capacity over the limit, stock over capacity, missing or invalid fields |
| `ReplaceWarehouseUseCaseTest` (10) | Unit | Old archived and new created; replaced warehouse not counted; move to another location | Unknown code, unknown or full location, capacity too small for current stock, stock mismatch; a failed replace leaves the old warehouse active |
| `ArchiveWarehouseUseCaseTest` (3) | Unit | Archive | Archive twice, unknown warehouse |
| `FulfilmentRulesTest` (5) | Unit | First assignment; allowed edge cases | Duplicate; each of the 3 limits |
| `LocationGatewayTest` (3) | Unit | Known location | Unknown location, null |
| `LegacyStoreSyncTest` (2) | Unit | Short store names | Legacy failure is logged, not thrown |
| `WarehouseEndpointTest` (7) | Endpoint | List, create then get, archive, replace | Every 400 case; 404 for unknown or non-numeric ids |
| `StoreEndpointTest` (9) | Endpoint | Create, PUT and PATCH sync to legacy after commit; version handling | Duplicate name returns 409 with no sync; 404 with no sync |
| `FulfilmentEndpointTest` (5) | Endpoint | Assign, list, unassign | 400, 404, and 409 for each limit |
| `ConcurrencyTest` (8) | Concurrency | — | Concurrent archive or replace, location limit, 5-product limit, lost updates, lock timeout (503), unique index |
| `HealthCheckTest` (2) | Endpoint | Liveness and readiness, including the database | — |
| `ProductEndpointTest` (1) | Endpoint | Provided CRUD test | — |
| `WarehouseEndpointIT` (2) | Integration | List and archive against the packaged app | — |

**Coverage:** 91% of lines and 75% of branches, measured by JaCoCo across unit and endpoint tests; generated OpenAPI code is excluded. `verify` and CI fail below 80% line coverage. The report is at `target/jacoco-report/index.html`.

## Error handling and logging

- **Exceptions** map to status codes in one place (`GlobalExceptionMapper`, plus specific mappers for warehouse and lock errors). Every error response is built by `ErrorResponses`.
- **Log levels by severity:**
  - 4xx are logged at INFO, one line each; they're normal client errors.
  - 503 is logged at WARN; the request can be retried.
  - Other 5xx are logged at ERROR with the stack trace.
- **Business events** are logged at INFO: warehouse created, replaced or archived; fulfilment assigned or removed; store synced to the legacy system.

## Known limitations

- **Stale clients:** optimistic locking protects concurrent requests, but not a client that sends data it loaded long ago. The fix is `ETag` and `If-Match`, which changes the API.
- **Legacy delivery isn't guaranteed:** a failed legacy call is logged, not retried. An outbox would fix this.
- **Archiving a warehouse keeps its fulfilment assignments.** Whether it should is a business decision.
- **PATCH can't set a store's stock to 0,** because 0 means "not provided" for a primitive `int`.
- **The seed data breaks the location rules** (MWH.001 is over ZWOLLE-001's capacity). Rules are only checked on writes.
- **The advisory lock and the partial index are PostgreSQL-specific.**

## What I would do next

1. Add an error schema and the real status codes to the OpenAPI spec, plus contract tests.
2. Use an outbox for guaranteed delivery to the legacy system.
3. Add `ETag` and `If-Match` for Store and Product updates.
4. Move Store's logic out of the resource into a service with a repository, to match the warehouse design.
