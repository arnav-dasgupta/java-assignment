package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.ArchiveWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import org.jboss.logging.Logger;

@ApplicationScoped
public class ArchiveWarehouseUseCase implements ArchiveWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(ArchiveWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;

  public ArchiveWarehouseUseCase(WarehouseStore warehouseStore) {
    this.warehouseStore = warehouseStore;
  }

  @Override
  public void archive(Warehouse warehouse) {
    if (warehouse == null || warehouse.businessUnitCode == null) {
      throw new WarehouseNotFoundException("Warehouse to archive was not provided.");
    }

    // Lock the active warehouse so concurrent archive/replace/fulfilment changes are serialised;
    // a second archive then finds nothing active and fails with 404.
    Warehouse current = warehouseStore.findByBusinessUnitCodeForUpdate(warehouse.businessUnitCode);
    if (current == null) {
      throw new WarehouseNotFoundException(
          "No active warehouse with business unit code '" + warehouse.businessUnitCode + "'.");
    }

    current.archivedAt = LocalDateTime.now();
    warehouseStore.update(current);
    warehouse.archivedAt = current.archivedAt;
    LOGGER.infof("Archived warehouse %s (id %d)", current.businessUnitCode, current.id);
  }
}
