package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.util.List;
import java.util.Objects;

/** Validation rules shared by the create and replace use cases. */
final class WarehouseValidator {

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  WarehouseValidator(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  void validateRequiredFields(Warehouse warehouse) {
    if (warehouse == null) {
      throw new WarehouseValidationException("Warehouse must be provided.");
    }
    if (isBlank(warehouse.businessUnitCode)) {
      throw new WarehouseValidationException("Business unit code is required.");
    }
    if (isBlank(warehouse.location)) {
      throw new WarehouseValidationException("Location is required.");
    }
    if (warehouse.capacity == null || warehouse.capacity <= 0) {
      throw new WarehouseValidationException("Capacity must be a positive number.");
    }
    if (warehouse.stock == null || warehouse.stock < 0) {
      throw new WarehouseValidationException("Stock must be zero or a positive number.");
    }
  }

  Location resolveLocation(String identifier) {
    Location location = locationResolver.resolveByIdentifier(identifier);
    if (location == null) {
      throw new WarehouseValidationException("Location '" + identifier + "' is not valid.");
    }
    return location;
  }

  /**
   * Validates that the warehouse fits in the location: the number of active warehouses and the
   * summed capacity must stay within the location's limits. {@code excludedBusinessUnitCode} is
   * the warehouse being replaced (it will be archived), or null.
   */
  void validateLocationFeasibility(
      Warehouse warehouse, Location location, String excludedBusinessUnitCode) {
    List<Warehouse> others =
        warehouseStore.getAll().stream()
            .filter(w -> Objects.equals(w.location, location.identification))
            .filter(w -> !Objects.equals(w.businessUnitCode, excludedBusinessUnitCode))
            .toList();

    if (others.size() >= location.maxNumberOfWarehouses) {
      throw new WarehouseValidationException(
          "Maximum number of warehouses ("
              + location.maxNumberOfWarehouses
              + ") already reached for location '"
              + location.identification
              + "'.");
    }

    int usedCapacity = others.stream().mapToInt(w -> w.capacity == null ? 0 : w.capacity).sum();
    if (usedCapacity + warehouse.capacity > location.maxCapacity) {
      throw new WarehouseValidationException(
          "Capacity "
              + warehouse.capacity
              + " exceeds the remaining capacity ("
              + (location.maxCapacity - usedCapacity)
              + ") of location '"
              + location.identification
              + "'.");
    }
  }

  void validateStockFitsCapacity(Warehouse warehouse) {
    if (warehouse.stock > warehouse.capacity) {
      throw new WarehouseValidationException(
          "Stock " + warehouse.stock + " exceeds warehouse capacity " + warehouse.capacity + ".");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
