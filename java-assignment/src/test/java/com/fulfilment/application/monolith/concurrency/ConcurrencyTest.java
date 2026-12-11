package com.fulfilment.application.monolith.concurrency;

import static io.restassured.RestAssured.given;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fulfilment.application.monolith.common.DatabaseLocks;
import com.fulfilment.application.monolith.fulfilment.FulfilmentService;
import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.RecordingLegacyStoreManagerGateway;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.adapters.database.WarehouseRepository;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseConflictException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Proves that concurrent requests are serialised by the database locks.
 *
 * <p>Pattern: a background transaction takes a lock (exactly as a competing request would) and
 * holds it. A real HTTP request is then sent; it must still be waiting while the lock is held.
 * When the background transaction commits, the request continues, sees the committed state and
 * fails with the right status. This is deterministic, without relying on timing luck.
 */
@QuarkusTest
public class ConcurrencyTest {

  /** How long a request must stay blocked to count as "waiting" (lock timeout in tests: 1s). */
  private static final long BLOCKED_MS = 300;

  @Inject WarehouseRepository warehouseRepository;
  @Inject CreateWarehouseOperation createWarehouseOperation;
  @Inject FulfilmentService fulfilmentService;
  @Inject DatabaseLocks databaseLocks;
  @Inject ProductRepository productRepository;
  @Inject RecordingLegacyStoreManagerGateway legacyGateway;

  // ---------------------------------------------------------------- helpers

  /** Runs {@code work} in a new transaction on another thread and keeps it open until released. */
  private static final class HeldTransaction implements AutoCloseable {
    private final CountDownLatch acquired = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final CompletableFuture<Void> done;

    HeldTransaction(Runnable work) throws Exception {
      done =
          CompletableFuture.runAsync(
              () ->
                  QuarkusTransaction.requiringNew()
                      .run(
                          () -> {
                            work.run();
                            acquired.countDown();
                            try {
                              release.await(10, SECONDS);
                            } catch (InterruptedException e) {
                              Thread.currentThread().interrupt();
                            }
                          }));
      if (!acquired.await(10, SECONDS)) {
        done.get(1, SECONDS); // surface the failure
        throw new IllegalStateException("background transaction did not take its lock");
      }
    }

    /** Commits the background transaction. */
    void commit() throws Exception {
      release.countDown();
      done.get(10, SECONDS);
    }

    @Override
    public void close() {
      release.countDown();
    }
  }

  private static CompletableFuture<Response> async(Supplier<Response> request) {
    return CompletableFuture.supplyAsync(request);
  }

  private static void assertStillWaiting(CompletableFuture<Response> request) {
    assertThrows(
        TimeoutException.class,
        () -> request.get(BLOCKED_MS, MILLISECONDS),
        "request should be waiting for the lock");
  }

  private static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private static String warehouseJson(String bu, String location, int capacity, int stock) {
    return String.format(
        "{\"businessUnitCode\":\"%s\",\"location\":\"%s\",\"capacity\":%d,\"stock\":%d}",
        bu, location, capacity, stock);
  }

  private static String createWarehouse(String bu, String location, int capacity, int stock) {
    return given().contentType(ContentType.JSON)
        .body(warehouseJson(bu, location, capacity, stock))
        .post("warehouse").then().statusCode(201).extract().path("id");
  }

  private static long createStore() {
    return ((Number) given().contentType(ContentType.JSON)
            .body("{\"name\":\"" + unique("CS") + "\",\"quantityProductsInStock\":1}")
            .post("store").then().statusCode(201).extract().path("id"))
        .longValue();
  }

  private static long createProduct() {
    return ((Number) given().contentType(ContentType.JSON)
            .body("{\"name\":\"" + unique("CP") + "\",\"stock\":1}")
            .post("product").then().statusCode(201).extract().path("id"))
        .longValue();
  }

  /** Locks the active warehouse row and archives it, like a competing archive request would. */
  private void lockAndArchive(String bu) {
    Warehouse current = warehouseRepository.findByBusinessUnitCodeForUpdate(bu);
    current.archivedAt = LocalDateTime.now();
    warehouseRepository.update(current);
  }

  // ---------------------------------------------------------------- F2: warehouse row lock

  @Test
  void replaceWaitsForConcurrentArchiveAndThenReturns404() throws Exception {
    String bu = unique("MWH.C1");
    createWarehouse(bu, "AMSTERDAM-002", 10, 0);

    try (HeldTransaction archive = new HeldTransaction(() -> lockAndArchive(bu))) {
      var replace =
          async(() -> given().contentType(ContentType.JSON)
              .body(warehouseJson(bu, "AMSTERDAM-002", 10, 0))
              .post("warehouse/" + bu + "/replacement"));

      assertStillWaiting(replace);
      archive.commit();

      assertEquals(404, replace.get(10, SECONDS).statusCode());
    }
    // no active warehouse was created by the replacement
    assertEquals(null, warehouseRepository.findByBusinessUnitCode(bu));
  }

  @Test
  void secondConcurrentArchiveWaitsAndThenReturns404() throws Exception {
    String bu = unique("MWH.C2");
    String id = createWarehouse(bu, "EINDHOVEN-001", 10, 0);

    try (HeldTransaction firstArchive = new HeldTransaction(() -> lockAndArchive(bu))) {
      var secondArchive = async(() -> given().delete("warehouse/" + id));

      assertStillWaiting(secondArchive);
      firstArchive.commit();

      assertEquals(404, secondArchive.get(10, SECONDS).statusCode());
    }
  }

  @Test
  void fulfilmentForSameWarehouseWaitsAndThenEnforcesFiveProductLimit() throws Exception {
    String bu = unique("MWH.C3");
    createWarehouse(bu, "AMSTERDAM-001", 1, 0);
    for (int i = 0; i < 4; i++) {
      fulfilmentService.assign(createProduct(), createStore(), bu);
    }
    long fifthProduct = createProduct();
    long fifthStore = createStore();
    long sixthProduct = createProduct();
    long sixthStore = createStore();

    // the 5th product is assigned by a transaction that is still open
    try (HeldTransaction fifth =
        new HeldTransaction(() -> fulfilmentService.assign(fifthProduct, fifthStore, bu))) {
      var sixth =
          async(() -> given().contentType(ContentType.JSON)
              .body(String.format(
                  "{\"productId\":%d,\"storeId\":%d,\"warehouseBusinessUnitCode\":\"%s\"}",
                  sixthProduct, sixthStore, bu))
              .post("fulfilment"));

      // different store, so only the warehouse lock can make it wait
      assertStillWaiting(sixth);
      fifth.commit();

      assertEquals(409, sixth.get(10, SECONDS).statusCode());
    }
  }

  // ---------------------------------------------------------------- F3: location lock

  @Test
  void createAtSameLocationWaitsAndThenSeesTheLocationIsFull() throws Exception {
    // HELMOND-001 allows exactly one warehouse
    Warehouse first = new Warehouse();
    first.businessUnitCode = unique("MWH.C4");
    first.location = "HELMOND-001";
    first.capacity = 10;
    first.stock = 0;

    try (HeldTransaction firstCreate =
        new HeldTransaction(() -> createWarehouseOperation.create(first))) {
      var secondCreate =
          async(() -> given().contentType(ContentType.JSON)
              .body(warehouseJson(unique("MWH.C4"), "HELMOND-001", 10, 0))
              .post("warehouse"));

      assertStillWaiting(secondCreate);
      firstCreate.commit();

      Response response = secondCreate.get(10, SECONDS);
      assertEquals(400, response.statusCode());
      assertEquals(
          "Maximum number of warehouses (1) already reached for location 'HELMOND-001'.",
          response.path("error"));
    }
  }

  // ---------------------------------------------------------------- lock timeout -> 503

  @Test
  void requestThatWaitsLongerThanTheLockTimeoutGets503() throws Exception {
    try (HeldTransaction holder =
        new HeldTransaction(
            () -> databaseLocks.lockKey(DatabaseLocks.LOCATION_LOCK_NAMESPACE, "TILBURG-001"))) {
      Response response =
          given().contentType(ContentType.JSON)
              .body(warehouseJson(unique("MWH.C5"), "TILBURG-001", 1, 0))
              .post("warehouse");

      assertEquals(503, response.statusCode());
      assertNotNull(response.header("Retry-After"));
      holder.commit();
    }
  }

  // ---------------------------------------------------------------- F4: optimistic locking

  @Test
  void concurrentStoreUpdateLosesWith409AndDoesNotOverwrite() throws Exception {
    long id = createStore();
    String winner = unique("WIN");

    // another request has updated the store (version 0 -> 1) but not committed yet
    try (HeldTransaction first =
        new HeldTransaction(
            () -> {
              Store store = Store.findById(id);
              store.name = winner;
              Store.flush();
            })) {
      legacyGateway.reset();
      var second =
          async(() -> given().contentType(ContentType.JSON)
              .body("{\"name\":\"" + unique("LOSE") + "\",\"quantityProductsInStock\":5}")
              .put("store/" + id));

      // it read version 0; its UPDATE ... WHERE version = 0 waits for the first transaction
      assertStillWaiting(second);
      first.commit();

      Response response = second.get(10, SECONDS);
      assertEquals(409, response.statusCode());
      assertEquals(
          "Store with id of " + id + " was changed by another request. Reload and retry.",
          response.path("error"));
    }

    // the first update survived and the loser was not sent to the legacy system
    given().get("store/" + id).then().statusCode(200)
        .body("name", org.hamcrest.CoreMatchers.equalTo(winner),
              "version", org.hamcrest.CoreMatchers.equalTo(1));
    assertEquals(0, legacyGateway.calls().size());
  }

  @Test
  void concurrentProductUpdateLosesWith409AndDoesNotOverwrite() throws Exception {
    long id = createProduct();
    String winner = unique("WIN");

    try (HeldTransaction first =
        new HeldTransaction(
            () -> {
              Product product = productRepository.findById(id);
              product.name = winner;
              productRepository.flush();
            })) {
      var second =
          async(() -> given().contentType(ContentType.JSON)
              .body("{\"name\":\"" + unique("LOSE") + "\",\"stock\":5}")
              .put("product/" + id));

      assertStillWaiting(second);
      first.commit();

      assertEquals(409, second.get(10, SECONDS).statusCode());
    }

    given().get("product/" + id).then().statusCode(200)
        .body("name", org.hamcrest.CoreMatchers.equalTo(winner));
  }

  // ---------------------------------------------------------------- F1: unique index backstop

  @Test
  void databaseRejectsASecondActiveWarehouseWithTheSameCode() {
    String bu = unique("MWH.C6");

    // bypasses the use case (and its locks) to show the index alone guarantees the rule
    assertThrows(
        WarehouseConflictException.class,
        () ->
            QuarkusTransaction.requiringNew()
                .run(
                    () -> {
                      warehouseRepository.create(warehouse(bu, "AMSTERDAM-002"));
                      warehouseRepository.create(warehouse(bu, "ZWOLLE-002"));
                    }));

    // the whole transaction was rolled back
    assertEquals(null, warehouseRepository.findByBusinessUnitCode(bu));
  }

  private static Warehouse warehouse(String bu, String location) {
    Warehouse w = new Warehouse();
    w.businessUnitCode = bu;
    w.location = location;
    w.capacity = 1;
    w.stock = 0;
    w.createdAt = LocalDateTime.now();
    return w;
  }
}
