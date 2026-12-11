# Questions

Here we have 3 questions related to the code base for you to answer. It is not about right or wrong, but more about what's the reasoning behind your decisions.

1. In this code base, we have some different implementation strategies when it comes to database access layer and manipulation. If you would maintain this code base, would you refactor any of those? Why?

**Answer:**
```txt
Yes. Today there are three styles side by side:
- Store uses Panache active record (Store extends PanacheEntity, static Store.findById, entity.persist()).
- Product uses the Panache repository pattern (ProductRepository) but the resource still talks to it
  directly and holds all the logic.
- Warehouse uses a ports-and-adapters setup: domain model + WarehouseStore port, implemented by a
  Panache repository over a separate DbWarehouse JPA entity, with use cases in between.

I would converge on one approach, and the one I'd pick is the Warehouse style for anything with real
business rules, with a plain repository (Product style) being acceptable for trivial CRUD.

Why:
- Active record couples the domain object to JPA and to static calls, which makes unit testing hard
  (static methods can't be swapped out without extra tooling) and spreads persistence concerns into
  the REST layer. StoreResource is a good example: validation, persistence and legacy integration
  all live in the resource.
- A port/repository lets us test rules in isolation. The warehouse use-case tests in this repo run in
  milliseconds against an in-memory WarehouseStore, no Quarkus or database needed.
- Separating the domain model from the JPA entity keeps things like soft-delete (archivedAt) and ids
  as persistence decisions rather than leaking them everywhere.

Trade-offs: the hexagonal style costs mapping code and more classes, so I wouldn't force it on simple
CRUD. I'd refactor incrementally: first move Store logic out of the resource into a service behind a
repository (the transaction/after-commit concern already pushed us there), and only introduce full
ports where rules justify it. I'd also stop mixing transaction boundaries ad hoc: today they sit on
resources; I'd keep them at the application/use-case boundary consistently.
```
----
2. When it comes to API spec and endpoints handlers, we have an Open API yaml file for the `Warehouse` API from which we generate code, but for the other endpoints - `Product` and `Store` - we just coded directly everything. What would be your thoughts about what are the pros and cons of each approach and what would be your choice?

**Answer:**
```txt
Spec-first (Warehouse, OpenAPI -> generated interface):
+ The contract is explicit, reviewable and shareable before code exists; consumers can generate
  clients and mocks, and it's harder to change the API by accident.
+ Documentation can't drift from the implementation, since the code is generated from it.
- Generated code constrains you. In this assignment the generated method returns the bean, so the
  declared 201 for create can't be returned directly and needed a response filter; error responses
  aren't modelled at all (no error schema). Tweaking the generator or spec has a learning curve.
- Extra build step and tooling dependency; IDEs may need a build before sources resolve.

Code-first (Product, Store):
+ Fastest to write and change, full control over JAX-RS (status codes, Response, headers).
+ Fine for internal or short-lived endpoints.
- The contract is implicit; docs (if any) are generated after the fact and tend to be incomplete,
  and breaking changes slip through more easily. Consistency across endpoints depends on discipline
  (e.g. Product and Store each shipped an identical catch-all ErrorMapper,
  so one was dead code; I merged them into one shared mapper).

My choice: spec-first for any API consumed by other teams or systems, which here means all of them
if this monolith is being integrated with others. I'd also improve the spec itself: add an Error
schema and the real error codes (400/404/409), mark required fields, and use a `Response`-returning
generation option (or a 201-aware convention) so the implementation matches the contract without
workarounds. Whichever way we go, I'd pick one approach for the whole service and add a contract test
that checks the running app against the spec, so drift is caught in CI.
```
----
3. Given the need to balance thorough testing with time and resource constraints, how would you prioritize and implement tests for this project? Which types of tests would you focus on, and how would you ensure test coverage remains effective over time?

**Answer:**
```txt
Prioritise by risk and by cost to run:

1. Unit tests for business rules first. The warehouse validations (BU code uniqueness, location
   limits, capacity/stock, replacement rules) are where bugs would cost the most and they're cheap
   to test. With the domain behind ports, these run without Quarkus in milliseconds; I covered each
   rule plus boundary cases (exactly at the limit, archived codes being reusable, a failed
   replacement leaving the old warehouse untouched).
2. A thin layer of integration/endpoint tests (@QuarkusTest + Dev Services Postgres) for things unit
   tests can't prove: HTTP status codes and error bodies, transaction boundaries, JPA queries
   (archived rows excluded), and the Store "notify legacy only after commit" guarantee, including
   the failure case where the commit fails and nothing must be sent.
3. Contract tests against the OpenAPI spec, and a few end-to-end smoke tests on the packaged app
   (@QuarkusIntegrationTest) for the critical flows only. These are the slowest, so keep them few.

Keeping it effective over time:
- Run unit and integration tests on every PR. The integration-test plugin was only configured in
  the native profile, so the IT suite never ran; I wired it into the default build, and a GitHub
  Actions workflow now runs the full `verify` on every pull request.
- Enforce a coverage floor in CI (here 80% of lines; the build fails below it), but above the
  floor treat coverage as a signal, not a target: watch the trend and look at uncovered
  branches in domain code rather than chasing a percentage.
- Make tests independent: each creates its own data rather than relying on seed rows or order,
  since all @QuarkusTest classes share one database per run.
- Every bug fix comes with a regression test; review tests as seriously as production code.
- Occasionally run mutation testing (e.g. PIT) on the domain package to check the tests actually
  catch broken logic.
```