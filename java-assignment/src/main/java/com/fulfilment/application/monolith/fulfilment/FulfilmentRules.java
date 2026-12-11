package com.fulfilment.application.monolith.fulfilment;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure business rules for associating Warehouses as fulfilment units of Products for Stores.
 * Works on plain values so it can be unit tested without a database.
 */
public final class FulfilmentRules {

  public static final int MAX_WAREHOUSES_PER_PRODUCT_PER_STORE = 2;
  public static final int MAX_WAREHOUSES_PER_STORE = 3;
  public static final int MAX_PRODUCTS_PER_WAREHOUSE = 5;

  /** A minimal view of an existing assignment. */
  public record Assignment(Long productId, Long storeId, String warehouseBusinessUnitCode) {}

  public static class RuleViolation extends RuntimeException {
    public RuleViolation(String message) {
      super(message);
    }
  }

  private FulfilmentRules() {}

  /**
   * Validates adding {@code candidate} given the {@code existing} assignments (at least all those
   * for the candidate's store and warehouse). Throws {@link RuleViolation} if any rule is broken.
   */
  public static void validate(Assignment candidate, Collection<Assignment> existing) {
    if (existing.contains(candidate)) {
      throw new RuleViolation(
          "Warehouse "
              + candidate.warehouseBusinessUnitCode()
              + " already fulfils product "
              + candidate.productId()
              + " for store "
              + candidate.storeId()
              + ".");
    }

    // 1. Each Product can be fulfilled by max 2 different Warehouses per Store
    Set<String> warehousesForProductInStore =
        existing.stream()
            .filter(a -> Objects.equals(a.storeId(), candidate.storeId()))
            .filter(a -> Objects.equals(a.productId(), candidate.productId()))
            .map(Assignment::warehouseBusinessUnitCode)
            .collect(Collectors.toSet());
    if (!warehousesForProductInStore.contains(candidate.warehouseBusinessUnitCode())
        && warehousesForProductInStore.size() >= MAX_WAREHOUSES_PER_PRODUCT_PER_STORE) {
      throw new RuleViolation(
          "Product "
              + candidate.productId()
              + " is already fulfilled by "
              + MAX_WAREHOUSES_PER_PRODUCT_PER_STORE
              + " warehouses for store "
              + candidate.storeId()
              + ".");
    }

    // 2. Each Store can be fulfilled by max 3 different Warehouses
    Set<String> warehousesForStore =
        existing.stream()
            .filter(a -> Objects.equals(a.storeId(), candidate.storeId()))
            .map(Assignment::warehouseBusinessUnitCode)
            .collect(Collectors.toSet());
    if (!warehousesForStore.contains(candidate.warehouseBusinessUnitCode())
        && warehousesForStore.size() >= MAX_WAREHOUSES_PER_STORE) {
      throw new RuleViolation(
          "Store "
              + candidate.storeId()
              + " is already fulfilled by "
              + MAX_WAREHOUSES_PER_STORE
              + " warehouses.");
    }

    // 3. Each Warehouse can store max 5 types of Products (across all stores)
    Set<Long> productsInWarehouse =
        existing.stream()
            .filter(a -> Objects.equals(a.warehouseBusinessUnitCode(), candidate.warehouseBusinessUnitCode()))
            .map(Assignment::productId)
            .collect(Collectors.toSet());
    if (!productsInWarehouse.contains(candidate.productId())
        && productsInWarehouse.size() >= MAX_PRODUCTS_PER_WAREHOUSE) {
      throw new RuleViolation(
          "Warehouse "
              + candidate.warehouseBusinessUnitCode()
              + " already stores "
              + MAX_PRODUCTS_PER_WAREHOUSE
              + " product types.");
    }
  }
}
