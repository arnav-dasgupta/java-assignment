# Questions

Here we have 3 questions related to the code base for you to answer. It is not about right or wrong, but more about what's the reasoning behind your decisions.

1. In this code base, we have some different implementation strategies when it comes to database access layer and manipulation. If you would maintain this code base, would you refactor any of those? Why?

**Answer:**
```txt
There are three styles side by side:
- Store: active record (Store.findById, entity.persist()), with all logic in the REST resource.
- Product: a repository, but the logic still lives in the resource.
- Warehouse: use cases behind a WarehouseStore port, with a separate JPA entity.

I'd converge on the Warehouse style wherever there are business rules, and accept a plain repository
for simple CRUD. Active record ties the domain to JPA and static calls, which makes testing hard
and pushes logic into the resource; StoreResource mixes validation, persistence and legacy sync. The
port lets the warehouse rules be unit-tested in milliseconds, without a database.

The cost is more classes and mapping code, so I'd refactor incrementally by first moving Store's logic into a service with a repository and keep transaction boundaries at the service layer instead of keeping on resources.
```
----
2. When it comes to API spec and endpoints handlers, we have an Open API yaml file for the `Warehouse` API from which we generate code, but for the other endpoints - `Product` and `Store` - we just coded directly everything. What would be your thoughts about what are the pros and cons of each approach and what would be your choice?

**Answer:**
```txt
Warehouse API's spec approach has a contract that can be reviewed before coding and the source API docs are the only place of change so it's easier to maintain.
- Generated code is a bit constrained here. Warehouse create couldn't return 201 without a filter and the spec has no error schema.

Product and Store APIs give full control over status codes and headers. But the contract is implicit, drifts easily and consistency depends on discipline (which is very hard to maintain over time). In this codebase Product and Store each had an identical error mapper where one of them was dead code.

My choice would be spec-first for any API other teams or systems consume, with one approach for the whole
service. I'd also fix the spec itself by adding error schema, real status codes, required fields and add a
contract test in CI that checks the running app against it.
```
----
3. Given the need to balance thorough testing with time and resource constraints, how would you prioritize and implement tests for this project? Which types of tests would you focus on, and how would you ensure test coverage remains effective over time?

**Answer:**
```txt
Prioritise by risk and by cost to run:
1. Unit tests for the business rules first: the warehouse and fulfilment validations are where bugs
   cost the most, and they're cheap to test. Cover each rule plus its boundaries (exactly at a limit,
   a failed replacement leaving the old warehouse intact).
2. Endpoint tests against a real database for what unit tests can't prove: status codes,
   transactions, queries, and guarantees such as "notify the legacy system only after commit".
3. A few end-to-end tests on the packaged app, for critical flows only, because they're slowest.

Keeping it effective:
- Run everything on every pull request. CI does this here, and fails below 80% line coverage.
- Above that floor, treat coverage as a signal: look at which domain branches are uncovered, not the
  percentage.
- Keep tests independent of order and shared data.
- Add a regression test with every bug fix.
```