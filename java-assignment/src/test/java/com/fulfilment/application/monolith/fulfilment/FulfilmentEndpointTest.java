package com.fulfilment.application.monolith.fulfilment;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Each test uses its own new stores and products, so tests are order-independent. Warehouses are
 * limited per location, so the per-store rules reuse the seeded warehouses (MWH.001/012/023) and
 * only tests that need an unused warehouse create one.
 */
@QuarkusTest
public class FulfilmentEndpointTest {

  private static String unique(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private static long store() {
    return ((Number)
            given().contentType(ContentType.JSON)
                .body("{\"name\":\"" + unique("FS") + "\",\"quantityProductsInStock\":1}")
                .post("store").then().statusCode(201).extract().path("id"))
        .longValue();
  }

  private static long product() {
    return ((Number)
            given().contentType(ContentType.JSON)
                .body("{\"name\":\"" + unique("FP") + "\",\"stock\":1}")
                .post("product").then().statusCode(201).extract().path("id"))
        .longValue();
  }

  /** AMSTERDAM-001 allows 5 warehouses / capacity 100; seed uses 1 warehouse / 50. */
  private static String warehouse() {
    String bu = unique("MWH.F");
    given().contentType(ContentType.JSON)
        .body("{\"businessUnitCode\":\"" + bu + "\",\"location\":\"AMSTERDAM-001\",\"capacity\":1,\"stock\":0}")
        .post("warehouse").then().statusCode(201);
    return bu;
  }

  private static int assign(long product, long store, String warehouse) {
    return given().contentType(ContentType.JSON)
        .body(String.format(
            "{\"productId\":%d,\"storeId\":%d,\"warehouseBusinessUnitCode\":\"%s\"}",
            product, store, warehouse))
        .post("fulfilment")
        .then()
        .extract()
        .statusCode();
  }

  private static void expect(int status, int actual) {
    org.junit.jupiter.api.Assertions.assertEquals(status, actual);
  }

  @Test
  void assignListAndUnassign() {
    long store = store();
    long product = product();

    Number id =
        given().contentType(ContentType.JSON)
            .body(String.format(
                "{\"productId\":%d,\"storeId\":%d,\"warehouseBusinessUnitCode\":\"MWH.012\"}",
                product, store))
            .post("fulfilment")
            .then()
            .statusCode(201)
            .body("warehouseBusinessUnitCode", equalTo("MWH.012"))
            .extract()
            .path("id");

    given().get("fulfilment?storeId=" + store).then().statusCode(200).body("$", hasSize(1));

    expect(409, assign(product, store, "MWH.012")); // duplicate

    given().delete("fulfilment/" + id).then().statusCode(204);
    given().delete("fulfilment/" + id).then().statusCode(404);
    given().get("fulfilment?storeId=" + store).then().body("$", hasSize(0));
  }

  @Test
  void unknownReferencesReturn404AndMissingFields400() {
    long store = store();
    long product = product();

    expect(404, assign(999999, store, "MWH.012"));
    expect(404, assign(product, 999999, "MWH.012"));
    expect(404, assign(product, store, "MWH.UNKNOWN"));
    given().contentType(ContentType.JSON).body("{}").post("fulfilment").then().statusCode(400);
  }

  @Test
  void productLimitedToTwoWarehousesPerStore() {
    long store = store();
    long product = product();

    expect(201, assign(product, store, "MWH.001"));
    expect(201, assign(product, store, "MWH.012"));
    expect(409, assign(product, store, "MWH.023"));
  }

  @Test
  void storeLimitedToThreeWarehouses() {
    long store = store();

    expect(201, assign(product(), store, "MWH.001"));
    expect(201, assign(product(), store, "MWH.012"));
    expect(201, assign(product(), store, "MWH.023"));
    expect(409, assign(product(), store, warehouse()));
  }

  @Test
  void warehouseLimitedToFiveProductTypes() {
    String warehouse = warehouse();
    for (int i = 0; i < 5; i++) {
      expect(201, assign(product(), store(), warehouse));
    }
    expect(409, assign(product(), store(), warehouse));
  }
}
