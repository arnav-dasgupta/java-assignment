package com.fulfilment.application.monolith.fulfilment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.fulfilment.FulfilmentRules.Assignment;
import com.fulfilment.application.monolith.fulfilment.FulfilmentRules.RuleViolation;
import java.util.List;
import org.junit.jupiter.api.Test;

public class FulfilmentRulesTest {

  private static Assignment a(long product, long store, String warehouse) {
    return new Assignment(product, store, warehouse);
  }

  private static String violation(Assignment candidate, List<Assignment> existing) {
    return assertThrows(RuleViolation.class, () -> FulfilmentRules.validate(candidate, existing))
        .getMessage();
  }

  @Test
  void allowsFirstAssignment() {
    assertDoesNotThrow(() -> FulfilmentRules.validate(a(1, 1, "W1"), List.of()));
  }

  @Test
  void rejectsDuplicate() {
    assertTrue(violation(a(1, 1, "W1"), List.of(a(1, 1, "W1"))).contains("already fulfils"));
  }

  @Test
  void productCanHaveAtMostTwoWarehousesPerStore() {
    List<Assignment> existing = List.of(a(1, 1, "W1"), a(1, 1, "W2"));

    assertTrue(violation(a(1, 1, "W3"), existing).contains("2 warehouses for store"));
    // the same product in another store is fine
    assertDoesNotThrow(() -> FulfilmentRules.validate(a(1, 2, "W3"), existing));
  }

  @Test
  void storeCanHaveAtMostThreeWarehouses() {
    List<Assignment> existing = List.of(a(1, 1, "W1"), a(2, 1, "W2"), a(3, 1, "W3"));

    assertTrue(violation(a(4, 1, "W4"), existing).contains("3 warehouses"));
    // an extra product from a warehouse already serving the store is fine
    assertDoesNotThrow(() -> FulfilmentRules.validate(a(4, 1, "W3"), existing));
  }

  @Test
  void warehouseCanStoreAtMostFiveProductTypes() {
    List<Assignment> existing =
        List.of(a(1, 1, "W1"), a(2, 2, "W1"), a(3, 3, "W1"), a(4, 4, "W1"), a(5, 5, "W1"));

    assertTrue(violation(a(6, 6, "W1"), existing).contains("5 product types"));
    // an already stored product for another store does not add a product type
    assertDoesNotThrow(() -> FulfilmentRules.validate(a(5, 6, "W1"), existing));
  }
}
