# Implementation Notes

Notes on the decisions, assumptions and known limitations of this solution. The answers to the assignment questions are in [QUESTIONS.md](QUESTIONS.md).

## Running the tests

```sh
./mvnw test           # unit + @QuarkusTest endpoint and concurrency tests (61)
./mvnw clean verify   # the above, then the integration tests (2) and the 80% coverage gate
```

- **Use JDK 17 or 21.** The project's Quarkus version (3.13) can't start on JDK 25: Byte Buddy rejects the class format, so every `@QuarkusTest` fails at startup. That includes the `ProductEndpointTest` that came with the repository.
- Both kinds of test use Quarkus Dev Services, which starts a throwaway PostgreSQL container, so Docker must be running. Testcontainers is told to use Docker API version 1.44 (`docker.api.version` in `pom.xml`): its older default is rejected by Docker Engine 29, which broke the first CI run. This needs Docker 25 or newer. That includes the integration tests: Dev Services overrides the production database URL for them, so the PostgreSQL container from the README is **not** needed.
- To run the integration tests against the README's PostgreSQL on `localhost:15432` instead, start it as the README describes and add `-Dquarkus.devservices.enabled=false`. I checked both setups; the tests pass in each.
- **Coverage gate:** `verify` fails the build if line coverage is below **80%**. Use `clean verify`: the coverage data file is appended to across runs, so leftover data from an earlier run could hide a drop.
- **CI:** `.github/workflows/ci.yml` runs `./mvnw -B clean verify` on JDK 21 for every pull request and every push to `main`, so a PR below 80% fails. It uploads the coverage report as a build artifact, and the test reports when the build fails.
- **Coverage report:** `./mvnw test` writes an HTML report to `target/jacoco-report/index.html` (also `jacoco.xml` and `jacoco.csv`). See [Coverage](#coverage).
- The suite has 61 tests: unit tests for the warehouse use cases, location lookup and fulfilment rules; endpoint tests for Warehouse, Store, Product and Fulfilment; and concurrency tests for the locking (`ConcurrencyTest`).

## What was implemented

| Task | Where |
|---|---|
| Location lookup | `location/LocationGateway` |
| Store: legacy sync only after commit | `stores/StoreResource`, `StoreChangedEvent`, `LegacyStoreSyncObserver` |
| Warehouse: create / get / archive / replace | `warehouses/adapters/...`, `warehouses/domain/usecases/...` |
| Bonus: warehouse fulfilment of products per store | `fulfilment/...` |
| Concurrency safety for the limits and the one-active-warehouse rule | `common/DatabaseLocks`, `WarehouseRepository`, `import.sql` |
| Optimistic locking for Store and Product updates | `@Version` on `Store` and `Product`, `common/ConflictAwareFlush` |

### Store: legacy sync after commit
`StoreResource` no longer calls the legacy gateway directly. It fires a `StoreChangedEvent`, and `LegacyStoreSyncObserver` handles it with `@Observes(during = TransactionPhase.AFTER_SUCCESS)`. The legacy system is called only if the transaction commits. On rollback, such as a duplicate store name, nothing is sent. The event carries a snapshot of the saved values rather than the database-managed entity.

The tests prove the ordering. A test stand-in for the legacy gateway reads the store back in a separate, new transaction at the moment it is called, which only succeeds if the data is already committed.

### Duplicate error mappers merged
`ProductResource` and `StoreResource` each had an identical nested `ErrorMapper` registered for *all* exceptions, so only one of them was ever used; the coverage report showed the other at 0%. Both are replaced by a single `common/GlobalExceptionMapper`, with the same behaviour: a `WebApplicationException` keeps its status, and anything else becomes 500. The JSON error body (`exceptionType`, `code`, `error`) used to be built by hand in four places. It's now built only by `common/ErrorResponses`, which all mappers use, including the warehouse and lock-timeout ones.

### Existing bugs fixed in `StoreResource`
- PUT and PATCH sent the request body, which has no id, to the legacy system instead of the saved store.
- PATCH checked the existing entity's fields instead of the incoming ones, and it required `name`, which defeats a partial update.
- A duplicate store name returned **500** ("Error invoking subclass method"), because the unique constraint was only checked at commit, after the method had returned. POST, PUT and PATCH now flush inside the method and return **409 Conflict** with a clear message. The transaction is still rolled back, so the legacy system isn't called.

## Concurrency

Every rule here follows the pattern *read the current state → check the rule → write*. At PostgreSQL's default isolation level (READ COMMITTED), one transaction can't see another's uncommitted insert. Without locking, two concurrent requests could both pass a check and both commit, breaking the rule. Three mechanisms close this, each where it fits:

- **Unique constraints for "only one may exist" rules.** A partial unique index, `warehouse_active_bu_uk ON warehouse (businessUnitCode) WHERE archivedAt IS NULL` (in `import.sql`, because Hibernate annotations can't declare a partial index), guarantees one active warehouse per business unit code. The database enforces it for every writer, whatever the code path. A violation returns **409**.
- **Database locks for limits based on counts and totals**, which no constraint can express:
  - **Warehouse row lock** (`SELECT … FOR UPDATE`, via `findByBusinessUnitCodeForUpdate`). Taken by replace, archive and fulfilment, so requests for the same warehouse run one at a time. A second replace or archive waits, then finds the warehouse archived and gets **404**. A fulfilment assignment can't race the 5-product limit or an archive.
  - **Location lock** (PostgreSQL transaction-scoped advisory lock, `pg_advisory_xact_lock`). Locations live in memory, so there is no row to lock. Taken by create and by replace on the target location, so the warehouse-count and capacity checks can't race.
  - **Store row lock** (already in fulfilment) covers the per-store limits.
- **Optimistic locking for edits to a single record** (Store and Product). A `@Version` column makes Hibernate write `UPDATE … WHERE id = ? AND version = ?`. If another request saved the row first, the update matches no rows and the request gets **409** instead of silently overwriting the other change (a lost update).
  - Nothing waits up front. Edits rarely conflict, so failing the rare loser is cheaper than locking every update.
  - The changes are flushed inside the resource method, so the conflict is reported there rather than as a 500 at commit. It rolls back, so the legacy system is never sent the losing update.
  - `version` is returned in responses and ignored in request bodies (`READ_ONLY`). The seeded rows in `import.sql` set `version = 0`; without it, the first update of a seeded row would fail.
  - `StoreChangedEvent` carries the new version, so the legacy side can ignore updates that arrive out of order.
  - It isn't used for the warehouse limits: those are broken by *inserting* new rows, and a version on existing rows can't detect inserts.
- **Lock order** is always location → store → warehouse, to avoid deadlocks.
- **Lock timeout.** Waiting for any lock is capped at `app.lock-timeout` (5s; 1s in tests) using `SET LOCAL lock_timeout`. A request that times out, or loses a deadlock, gets **503** with `Retry-After`.

The locks are held by the database until the transaction commits or rolls back, and the version check also happens in the database, so all of this protects every instance of the service.

**Considered and rejected: `synchronized` with a mutex per warehouse number.** It works only if three conditions hold:
1. The lock must wrap the commit. `@Transactional` commits after the method returns, so a `synchronized` method releases its lock *before* the commit, and the race remains. The transaction would have to be started and committed by hand inside the block.
2. The service must run as a single instance. Each JVM has its own mutexes.
3. One key isn't enough. Creates also need a per-location mutex, which brings back lock ordering, and the mutex map grows with every key ever used.

Database locks meet all three without extra code, and also cover writers outside this service.

**How it's tested** (`ConcurrencyTest`): a background transaction takes a lock, or saves an update without committing it, exactly as a competing request would, and holds it. A real HTTP request is then sent and must still be waiting. After the background transaction commits, the request has to fail with the right status (404, 409 or 400), based on the committed state. For Store and Product, the second update must get 409 and the first update must survive. This is deterministic and doesn't rely on timing. I checked the Store test by temporarily removing `@Version`: the losing update then returned 200 and overwrote the first. Further tests cover the 503 timeout and the unique index rejecting a second active warehouse even when the locks are bypassed.

**Found while implementing:** Hibernate runs inserts before updates when it flushes. In a replacement, the new active row would have been inserted before the old one was archived, breaking the unique index. `WarehouseRepository.update()` now flushes immediately.

## Coverage

`quarkus-jacoco` measures `@QuarkusTest` classes. On its own it would miss the plain unit tests (use cases, rules, location lookup), so the standard `jacoco-maven-plugin` agent also runs, writing to the same data file. One report then covers all tests. I checked this: a validation branch that only a unit test reaches shows as covered. Code generated from the OpenAPI spec (`com.warehouse.api`) is excluded.

At the time of writing: **88% of lines, 75% of branches** overall. The domain rules, where bugs would cost the most, are best covered: 100% of lines and 94% of branches in `warehouses.domain.usecases`. The build enforces a **floor of 80% line coverage** (`coverage-check` in `pom.xml`, threshold in the `coverage.minimum.lines` property):
- **Where:** the gate runs inside `./mvnw verify`, and CI runs `verify` on every pull request. A local `verify` and a PR fail the same way, with no CI-only logic.
- **Why not a pre-commit hook:** the full suite takes about a minute and needs Docker, which is too slow to run on every commit. CI is the place for the gate.
- **Why lines, not branches:** branch coverage is 75%, so an 80% branch rule would fail today. If the requirement means branches, the next step is tests for the remaining defensive branches, mostly in the exception mappers and `WarehouseRepository`.
- **Checked:** the gate uses the same data and exclusions as the HTML report, and the per-class numbers match. With only two test classes, coverage drops to 8% and the build fails ("lines covered ratio is 0.08, but expected minimum is 0.80"); the full suite passes.

Above the floor, I still treat the number as a signal rather than a goal: I look at *which* branches in the domain code are uncovered.

What the report shows as not covered, and why:
- **`LegacyStoreManagerGateway`: 0%, by design.** Tests replace it with a recording stand-in to check *when* it's called.
- **The HTTP 409 mapping of `WarehouseConflictException`.** The unique-index test calls the repository directly, so the mapper itself isn't reached. A real request only reaches it when two creates of the same code at *different* locations race.
- **Database failures other than conflicts and lock timeouts.** These are the defensive `throw e` branches.

## Assumptions

- **Location capacity** is the total capacity of all **active** warehouses at the location, plus the new one. This follows the comment on `Location.maxCapacity`. In addition, a warehouse's stock may not exceed its own capacity.
- **Business unit code uniqueness** applies to active warehouses only. Archived warehouses keep their code for history, and a replacement reuses it by design.
- **Replacement:**
  - The warehouse being replaced doesn't count against the location's warehouse limit or capacity total, because it is archived in the same transaction.
  - The replacement may move to a different location, and then that location's limits apply.
  - Archiving the old warehouse and creating the new one happen in a single transaction.
- **`/warehouse/{id}` uses the database id**, as the provided integration test does (`DELETE /warehouse/1`), not the business unit code. A non-numeric or unknown id returns 404. Replacement is addressed by business unit code, as the spec defines it.
- **Archived warehouses are hidden** from the list and get-by-id endpoints, and archiving the same warehouse again returns 404.
- **Error codes:** 400 for validation errors and 404 for not found, as declared in the OpenAPI spec. The fulfilment endpoint also uses 409 for a duplicate or a broken limit, the Store endpoints use 409 for a duplicate name, a concurrent duplicate business unit code gets 409, and so does a concurrent update to the same Store or Product (and a duplicate Product name, which used to give a 500). A lock wait timeout gets 503. Errors are returned as JSON in the same format as the existing error mappers.
- **Fulfilment** refers to warehouses by business unit code, so assignments carry over to a replacement warehouse. The limit of 5 product types per warehouse counts distinct products across all stores.

## Known limitations

- **Optimistic locking protects only concurrent requests, not stale clients.** The version is checked between each request's own read and write. A client that loaded a store minutes ago and then PUTs old data still overwrites newer changes. The full fix is to make clients send the version back: an `ETag` on GET, and `If-Match` on PUT/PATCH answered with `412 Precondition Failed` when stale. I left this out because it changes the API contract.
- **The legacy system doesn't use the version yet.** The event carries it, but the simulated gateway ignores it. Updates arriving out of order are only dropped if the real receiver compares versions.
- **Assigning fulfilment while the product is being deleted** fails on the foreign key and returns a 500, not a 404. Rare, and harmless to the data.
- **The advisory lock and the partial index are PostgreSQL-specific.** That's acceptable because PostgreSQL is the project's database; both are hidden behind `WarehouseStore` and `DatabaseLocks`.
- **Archiving a warehouse leaves its fulfilment assignments in place.** It's an open business question whether archiving should be blocked while assignments exist, or should remove them. Replacement is unaffected.
- **PATCH can't set stock to 0** on a store, because `quantityProductsInStock` is a primitive `int` and 0 is read as "not provided". A nullable type, or JSON Merge Patch, would fix it.
- **The seed data already breaks the rules:** MWH.001 has capacity 100 at ZWOLLE-001, whose limit is 40. Rules are only checked when writing, so existing data is listed as-is.
- **Legacy sync is "after commit", not guaranteed delivery.** If the legacy call fails, the database change stays committed and the failure is only logged. Delivery would need an outbox pattern: record the change in the same transaction and send it from there, with retries.

## Workarounds

- **201 on warehouse creation.** The interface generated from the OpenAPI spec returns the warehouse object directly, which defaults to 200, and annotations on the implementing method are ignored. `WarehouseCreatedStatusFilter` changes a successful create response to 201. A cleaner fix is to generate methods that return a `Response`, or to adjust the spec and generator settings.
- **Integration tests weren't wired into the default build.** The failsafe plugin was only configured in the `native` profile, so `WarehouseEndpointIT` never ran. It's now configured in the main build: `./mvnw verify` runs it, while `test` and `package` are unchanged. I re-enabled the IT's archive checks and fixed their order with `@TestMethodOrder`. The second test archives MWH.001, which the first expects to be listed, so they only passed by luck of JUnit's default ordering.

## What I would do next

1. Add an error format, required fields and the real error codes (400/404/409) to the OpenAPI spec.
2. Replace the after-commit observer with an outbox for guaranteed delivery to the legacy system.
3. Expose the version as an `ETag` and require `If-Match` on Store and Product updates, so stale clients get `412`.
4. Settle on one database access style. Move Store's logic out of the resource into a service backed by a repository.
5. Add contract tests against the OpenAPI spec.
