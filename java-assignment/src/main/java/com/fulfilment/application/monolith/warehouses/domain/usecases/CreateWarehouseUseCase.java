package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import org.jboss.logging.Logger;

@ApplicationScoped
public class CreateWarehouseUseCase implements CreateWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(CreateWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;
  private final WarehouseValidator validator;

  public CreateWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.validator = new WarehouseValidator(warehouseStore, locationResolver);
  }

  @Override
  public void create(Warehouse warehouse) {
    validator.validateRequiredFields(warehouse);

    // Serialise changes per location so the limit checks below can't race with another
    // transaction. Lock order everywhere: location -> store -> warehouse.
    warehouseStore.lockLocation(warehouse.location);

    // Business Unit Code Verification (the unique index on active codes is the backstop)
    if (warehouseStore.findByBusinessUnitCode(warehouse.businessUnitCode) != null) {
      throw new WarehouseValidationException(
          "Warehouse with business unit code '" + warehouse.businessUnitCode + "' already exists.");
    }

    // Location Validation
    Location location = validator.resolveLocation(warehouse.location);

    // Warehouse Creation Feasibility + Capacity Validation
    validator.validateLocationFeasibility(warehouse, location, null);

    // Stock Validation
    validator.validateStockFitsCapacity(warehouse);

    // if all went well, create the warehouse
    warehouse.createdAt = LocalDateTime.now();
    warehouse.archivedAt = null;
    warehouseStore.create(warehouse);
    LOGGER.infof(
        "Created warehouse %s (id %d) at %s with capacity %d and stock %d",
        warehouse.businessUnitCode,
        warehouse.id,
        warehouse.location,
        warehouse.capacity,
        warehouse.stock);
  }
}
