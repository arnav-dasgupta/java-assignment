package com.fulfilment.application.monolith.fulfilment;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;

@ApplicationScoped
public class FulfilmentAssignmentRepository implements PanacheRepository<FulfilmentAssignment> {

  /** All assignments that touch the given store or the given warehouse. */
  public List<FulfilmentAssignment> findRelevantFor(Long storeId, String warehouseBusinessUnitCode) {
    return list(
        "store.id = ?1 or warehouseBusinessUnitCode = ?2", storeId, warehouseBusinessUnitCode);
  }

  public List<FulfilmentAssignment> findByStore(Long storeId) {
    return list("store.id", storeId);
  }

  public List<FulfilmentAssignment> findByWarehouse(String warehouseBusinessUnitCode) {
    return list("warehouseBusinessUnitCode", warehouseBusinessUnitCode);
  }
}
