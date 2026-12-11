package com.fulfilment.application.monolith.warehouses.domain.ports;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.util.List;

public interface WarehouseStore {

  List<Warehouse> getAll();

  void create(Warehouse warehouse);

  void update(Warehouse warehouse);

  void remove(Warehouse warehouse);

  Warehouse findByBusinessUnitCode(String buCode);

  /**
   * Like {@link #findByBusinessUnitCode} but locks the active warehouse until the transaction
   * ends, so concurrent changes to the same warehouse are applied one after the other. Use it
   * before changing a warehouse or relying on it staying active.
   */
  Warehouse findByBusinessUnitCodeForUpdate(String buCode);

  /**
   * Locks the location until the transaction ends, so the location limits (number of warehouses,
   * total capacity) are checked and changed by one transaction at a time.
   */
  void lockLocation(String locationIdentifier);
}
