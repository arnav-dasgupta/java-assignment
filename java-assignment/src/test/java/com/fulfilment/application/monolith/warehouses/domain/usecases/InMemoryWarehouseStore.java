package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Simple in-memory fake of the persistence port, keeping archived rows like the real store. */
class InMemoryWarehouseStore implements WarehouseStore {

  final List<Warehouse> rows = new ArrayList<>();
  final List<String> lockedLocations = new ArrayList<>();
  final List<String> lockedWarehouses = new ArrayList<>();
  private long nextId = 1;

  Warehouse add(String buCode, String location, int capacity, int stock) {
    Warehouse w = new Warehouse();
    w.businessUnitCode = buCode;
    w.location = location;
    w.capacity = capacity;
    w.stock = stock;
    w.createdAt = LocalDateTime.now().minusDays(1);
    create(w);
    return w;
  }

  @Override
  public List<Warehouse> getAll() {
    return rows.stream().filter(w -> w.archivedAt == null).map(this::copy).toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    Warehouse row = copy(warehouse);
    row.id = nextId++;
    warehouse.id = row.id;
    rows.add(row);
  }

  @Override
  public void update(Warehouse warehouse) {
    Warehouse row = active(warehouse.businessUnitCode);
    if (row == null) {
      throw new IllegalStateException("not found");
    }
    row.location = warehouse.location;
    row.capacity = warehouse.capacity;
    row.stock = warehouse.stock;
    row.createdAt = warehouse.createdAt;
    row.archivedAt = warehouse.archivedAt;
  }

  @Override
  public void remove(Warehouse warehouse) {
    rows.remove(active(warehouse.businessUnitCode));
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    Warehouse row = active(buCode);
    return row == null ? null : copy(row);
  }

  @Override
  public Warehouse findByBusinessUnitCodeForUpdate(String buCode) {
    lockedWarehouses.add(buCode);
    return findByBusinessUnitCode(buCode);
  }

  @Override
  public void lockLocation(String locationIdentifier) {
    lockedLocations.add(locationIdentifier);
  }

  List<Warehouse> allRowsFor(String buCode) {
    return rows.stream().filter(w -> Objects.equals(w.businessUnitCode, buCode)).toList();
  }

  private Warehouse active(String buCode) {
    return rows.stream()
        .filter(w -> Objects.equals(w.businessUnitCode, buCode) && w.archivedAt == null)
        .findFirst()
        .orElse(null);
  }

  private Warehouse copy(Warehouse w) {
    Warehouse c = new Warehouse();
    c.id = w.id;
    c.businessUnitCode = w.businessUnitCode;
    c.location = w.location;
    c.capacity = w.capacity;
    c.stock = w.stock;
    c.createdAt = w.createdAt;
    c.archivedAt = w.archivedAt;
    return c;
  }
}
