package com.fulfilment.application.monolith.stores;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class StoreEndpointTest {

  @Inject RecordingLegacyStoreManagerGateway legacyGateway;

  @BeforeEach
  void reset() {
    legacyGateway.reset();
  }

  private Integer createStore(String name, int stock) {
    return given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"" + name + "\",\"quantityProductsInStock\":" + stock + "}")
        .when()
        .post("store")
        .then()
        .statusCode(201)
        .extract()
        .path("id");
  }

  @Test
  void versionIsReturnedIncrementedAndNeverTakenFromTheRequest() {
    // a version sent by the client is ignored
    Integer id =
        given()
            .contentType(ContentType.JSON)
            .body("{\"name\":\"T-VERSION\",\"quantityProductsInStock\":1,\"version\":99}")
            .when()
            .post("store")
            .then()
            .statusCode(201)
            .body("version", equalTo(0))
            .extract()
            .path("id");

    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-VERSION\",\"quantityProductsInStock\":2,\"version\":99}")
        .when()
        .put("store/" + id)
        .then()
        .statusCode(200)
        .body("version", equalTo(1));

    // the legacy event carries the new version, so a receiver can drop out-of-order updates
    var call = legacyGateway.calls().get(legacyGateway.calls().size() - 1);
    assertEquals(2, call.stock());
    assertEquals(1, call.version());
    assertTrue(call.committed());
  }

  @Test
  void updatingASeededStoreWorks() {
    // seeded rows need an explicit version in import.sql, or their first update fails
    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"BESTÅ\",\"quantityProductsInStock\":4}")
        .when()
        .put("store/3")
        .then()
        .statusCode(200)
        .body("version", equalTo(1));
  }

  @Test
  void createNotifiesLegacyWithCommittedData() {
    Integer id = createStore("T-CREATE", 7);

    assertEquals(1, legacyGateway.calls().size());
    var call = legacyGateway.calls().get(0);
    assertEquals("create", call.operation());
    assertEquals(id.longValue(), call.id());
    assertTrue(call.committed(), "legacy was called before the data was committed");
  }

  @Test
  void updateNotifiesLegacyWithPersistedEntityAfterCommit() {
    Integer id = createStore("T-UPDATE", 1);
    legacyGateway.reset();

    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-UPDATE-2\",\"quantityProductsInStock\":9}")
        .when()
        .put("store/" + id)
        .then()
        .statusCode(200);

    assertEquals(1, legacyGateway.calls().size());
    var call = legacyGateway.calls().get(0);
    assertEquals("update", call.operation());
    assertEquals(id.longValue(), call.id());
    assertEquals("T-UPDATE-2", call.name());
    assertEquals(9, call.stock());
    assertTrue(call.committed());
  }

  @Test
  void patchOnlyChangesProvidedFieldsAndNotifiesAfterCommit() {
    Integer id = createStore("T-PATCH", 4);
    legacyGateway.reset();

    given()
        .contentType(ContentType.JSON)
        .body("{\"quantityProductsInStock\":12}")
        .when()
        .patch("store/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo("T-PATCH"), "quantityProductsInStock", equalTo(12));

    assertEquals(1, legacyGateway.calls().size());
    var call = legacyGateway.calls().get(0);
    assertEquals("T-PATCH", call.name());
    assertEquals(12, call.stock());
    assertTrue(call.committed());
  }

  @Test
  void duplicateNameOnUpdateReturns409AndDoesNotNotifyLegacy() {
    createStore("T-DUP-A", 1);
    Integer id = createStore("T-DUP-B", 1);
    legacyGateway.reset();

    // the unique name constraint is violated, so the transaction is rolled back
    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-DUP-A\",\"quantityProductsInStock\":1}")
        .when()
        .put("store/" + id)
        .then()
        .statusCode(409)
        .body("error", equalTo("Store with name 'T-DUP-A' already exists."));

    assertTrue(legacyGateway.calls().isEmpty(), "legacy must not see uncommitted data");
    given().get("store/" + id).then().statusCode(200).body("name", equalTo("T-DUP-B"));
  }

  @Test
  void duplicateNameOnCreateReturns409AndDoesNotNotifyLegacy() {
    createStore("T-DUP-C", 1);
    legacyGateway.reset();

    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-DUP-C\",\"quantityProductsInStock\":2}")
        .when()
        .post("store")
        .then()
        .statusCode(409);

    assertTrue(legacyGateway.calls().isEmpty());
  }

  @Test
  void duplicateNameOnPatchReturns409() {
    createStore("T-DUP-D", 1);
    Integer id = createStore("T-DUP-E", 1);
    legacyGateway.reset();

    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-DUP-D\"}")
        .when()
        .patch("store/" + id)
        .then()
        .statusCode(409);

    assertTrue(legacyGateway.calls().isEmpty());
  }

  @Test
  void notFoundDoesNotNotifyLegacy() {
    given()
        .contentType(ContentType.JSON)
        .body("{\"name\":\"T-X\",\"quantityProductsInStock\":1}")
        .when()
        .put("store/999999")
        .then()
        .statusCode(404);

    assertTrue(legacyGateway.calls().isEmpty());
  }
}
