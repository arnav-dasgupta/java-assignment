package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import org.jboss.logging.Logger;

/**
 * Archives the currently active warehouse with the given business unit code and creates the new
 * one under the same code. Must run inside a transaction so both steps are atomic.
 */
@ApplicationScoped
public class ReplaceWarehouseUseCase implements ReplaceWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(ReplaceWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;
  private final WarehouseValidator validator;

  public ReplaceWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.validator = new WarehouseValidator(warehouseStore, locationResolver);
  }

  @Override
  public void replace(Warehouse newWarehouse) {
    validator.validateRequiredFields(newWarehouse);

    // Lock order everywhere: location -> store -> warehouse.
    // The target location's limits are checked below; the old location only loses a warehouse.
    warehouseStore.lockLocation(newWarehouse.location);

    // Lock the active warehouse: a concurrent replace/archive of the same code waits for us and
    // then finds it archived (404) instead of both succeeding.
    Warehouse current =
        warehouseStore.findByBusinessUnitCodeForUpdate(newWarehouse.businessUnitCode);
    if (current == null) {
      throw new WarehouseNotFoundException(
          "No active warehouse with business unit code '"
              + newWarehouse.businessUnitCode
              + "' to replace.");
    }

    // Location Validation
    Location location = validator.resolveLocation(newWarehouse.location);

    // Feasibility + capacity at the location; the warehouse being replaced will be archived
    validator.validateLocationFeasibility(newWarehouse, location, current.businessUnitCode);

    // Capacity Accommodation
    int currentStock = current.stock == null ? 0 : current.stock;
    if (newWarehouse.capacity < currentStock) {
      throw new WarehouseValidationException(
          "New capacity "
              + newWarehouse.capacity
              + " cannot accommodate the stock "
              + currentStock
              + " of the warehouse being replaced.");
    }

    // Stock Matching
    if (newWarehouse.stock != currentStock) {
      throw new WarehouseValidationException(
          "New stock "
              + newWarehouse.stock
              + " must match the stock "
              + currentStock
              + " of the warehouse being replaced.");
    }

    validator.validateStockFitsCapacity(newWarehouse);

    LocalDateTime now = LocalDateTime.now();

    current.archivedAt = now;
    warehouseStore.update(current);

    newWarehouse.id = null;
    newWarehouse.createdAt = now;
    newWarehouse.archivedAt = null;
    warehouseStore.create(newWarehouse);
    LOGGER.infof(
        "Replaced warehouse %s: archived id %d at %s, created id %d at %s with capacity %d",
        newWarehouse.businessUnitCode,
        current.id,
        current.location,
        newWarehouse.id,
        newWarehouse.location,
        newWarehouse.capacity);
  }
}
