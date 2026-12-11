package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

/**
 * Endpoint tests. Each test uses its own business unit codes and locations not used by the seed
 * data (or by other tests), so the tests do not depend on execution order.
 */
@QuarkusTest
public class WarehouseEndpointTest {

  private static final String PATH = "warehouse";

  private static String body(String bu, String location, int capacity, int stock) {
    return String.format(
        "{\"businessUnitCode\":\"%s\",\"location\":\"%s\",\"capacity\":%d,\"stock\":%d}",
        bu, location, capacity, stock);
  }

  private static String create(String bu, String location, int capacity, int stock) {
    return given()
        .contentType(ContentType.JSON)
        .body(body(bu, location, capacity, stock))
        .when()
        .post(PATH)
        .then()
        .statusCode(201)
        .body("id", notNullValue(), "businessUnitCode", equalTo(bu))
        .extract()
        .path("id");
  }

  @Test
  public void listsSeededWarehouses() {
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body(containsString("MWH.001"), containsString("MWH.012"), containsString("MWH.023"));
  }

  @Test
  public void createAndGetById() {
    String id = create("MWH.T-CREATE", "EINDHOVEN-001", 30, 5);

    given()
        .when()
        .get(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body(
            "businessUnitCode", equalTo("MWH.T-CREATE"),
            "location", equalTo("EINDHOVEN-001"),
            "capacity", equalTo(30),
            "stock", equalTo(5));
  }

  @Test
  public void createValidationErrorsReturn400() {
    // duplicate business unit code (seeded)
    postExpecting(body("MWH.012", "VETSBY-001", 10, 0), 400);
    // unknown location
    postExpecting(body("MWH.T-BAD1", "NOWHERE-001", 10, 0), 400);
    // capacity above location max (HELMOND-001 max capacity 45)
    postExpecting(body("MWH.T-BAD2", "HELMOND-001", 46, 0), 400);
    // stock above capacity
    postExpecting(body("MWH.T-BAD3", "HELMOND-001", 10, 11), 400);
    // missing fields
    postExpecting("{\"businessUnitCode\":\"MWH.T-BAD4\"}", 400);
    // max number reached (TILBURG-001 allows 1, seeded MWH.023 is there)
    postExpecting(body("MWH.T-BAD5", "TILBURG-001", 5, 0), 400);
  }

  private static void postExpecting(String json, int status) {
    given()
        .contentType(ContentType.JSON)
        .body(json)
        .when()
        .post(PATH)
        .then()
        .statusCode(status)
        .body("code", equalTo(status));
  }

  @Test
  public void getUnknownReturns404() {
    given().when().get(PATH + "/999999").then().statusCode(404);
    given().when().get(PATH + "/not-a-number").then().statusCode(404);
  }

  @Test
  public void archiveRemovesWarehouseFromActiveViews() {
    String id = create("MWH.T-ARCHIVE", "VETSBY-001", 50, 5);

    given().when().delete(PATH + "/" + id).then().statusCode(204);

    given().when().get(PATH).then().statusCode(200).body(not(containsString("MWH.T-ARCHIVE")));
    given().when().get(PATH + "/" + id).then().statusCode(404);
    given().when().delete(PATH + "/" + id).then().statusCode(404);
  }

  @Test
  public void replaceArchivesOldAndCreatesNewWithSameCode() {
    String oldId = create("MWH.T-REPLACE", "AMSTERDAM-002", 30, 10);

    String newId =
        given()
            .contentType(ContentType.JSON)
            .body(body("MWH.T-REPLACE", "AMSTERDAM-002", 40, 10))
            .when()
            .post(PATH + "/MWH.T-REPLACE/replacement")
            .then()
            .statusCode(200)
            .body("businessUnitCode", equalTo("MWH.T-REPLACE"), "capacity", equalTo(40))
            .extract()
            .path("id");

    assertNotEquals(oldId, newId);
    given().when().get(PATH + "/" + oldId).then().statusCode(404);
    given().when().get(PATH + "/" + newId).then().statusCode(200).body("capacity", equalTo(40));
  }

  @Test
  public void replaceValidationErrors() {
    create("MWH.T-REPLACE2", "ZWOLLE-002", 20, 10);
    String replacement = PATH + "/MWH.T-REPLACE2/replacement";

    // stock mismatch
    given().contentType(ContentType.JSON).body(body("MWH.T-REPLACE2", "ZWOLLE-002", 20, 9))
        .when().post(replacement).then().statusCode(400);
    // capacity cannot accommodate current stock
    given().contentType(ContentType.JSON).body(body("MWH.T-REPLACE2", "ZWOLLE-002", 5, 10))
        .when().post(replacement).then().statusCode(400);
    // body business unit code differs from path
    given().contentType(ContentType.JSON).body(body("MWH.OTHER", "ZWOLLE-002", 20, 10))
        .when().post(replacement).then().statusCode(400);
    // unknown business unit code
    given().contentType(ContentType.JSON).body(body("MWH.T-NONE", "ZWOLLE-002", 20, 10))
        .when().post(PATH + "/MWH.T-NONE/replacement").then().statusCode(404);

    // the original is still active and unchanged
    given().when().get(PATH).then().body(containsString("MWH.T-REPLACE2"));
  }
}
