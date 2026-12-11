package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.location.LocationGateway;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class CreateWarehouseUseCaseTest {

  private InMemoryWarehouseStore store;
  private CreateWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryWarehouseStore();
    useCase = new CreateWarehouseUseCase(store, new LocationGateway());
  }

  private static Warehouse warehouse(String bu, String location, Integer capacity, Integer stock) {
    Warehouse w = new Warehouse();
    w.businessUnitCode = bu;
    w.location = location;
    w.capacity = capacity;
    w.stock = stock;
    return w;
  }

  private String failureMessage(Warehouse w) {
    return assertThrows(WarehouseValidationException.class, () -> useCase.create(w)).getMessage();
  }

  @Test
  void createsValidWarehouse() {
    Warehouse w = warehouse("MWH.100", "AMSTERDAM-001", 60, 10);

    useCase.create(w);

    Warehouse saved = store.findByBusinessUnitCode("MWH.100");
    assertNotNull(saved);
    assertNotNull(saved.id);
    assertNotNull(saved.createdAt);
    assertNull(saved.archivedAt);
  }

  @Test
  void rejectsDuplicateBusinessUnitCode() {
    store.add("MWH.100", "AMSTERDAM-001", 10, 0);

    assertTrue(failureMessage(warehouse("MWH.100", "AMSTERDAM-001", 10, 0)).contains("already exists"));
  }

  @Test
  void allowsReusingBusinessUnitCodeOfArchivedWarehouse() {
    Warehouse old = store.add("MWH.100", "AMSTERDAM-001", 10, 0);
    store.rows.get(0).archivedAt = java.time.LocalDateTime.now();

    useCase.create(warehouse(old.businessUnitCode, "AMSTERDAM-001", 10, 0));

    assertEquals(2, store.allRowsFor("MWH.100").size());
  }

  @Test
  void rejectsUnknownLocation() {
    assertTrue(failureMessage(warehouse("MWH.100", "NOWHERE-001", 10, 0)).contains("not valid"));
  }

  @Test
  void rejectsWhenMaxNumberOfWarehousesReached() {
    store.add("MWH.001", "ZWOLLE-001", 10, 0); // ZWOLLE-001 allows 1 warehouse

    assertTrue(failureMessage(warehouse("MWH.100", "ZWOLLE-001", 10, 0)).contains("Maximum number"));
  }

  @Test
  void rejectsCapacityAboveLocationMax() {
    // ZWOLLE-002: max 2 warehouses, max capacity 50
    assertTrue(failureMessage(warehouse("MWH.100", "ZWOLLE-002", 51, 0)).contains("exceeds the remaining"));
  }

  @Test
  void rejectsCapacityAboveRemainingLocationCapacity() {
    store.add("MWH.001", "ZWOLLE-002", 30, 0);

    assertTrue(failureMessage(warehouse("MWH.100", "ZWOLLE-002", 21, 0)).contains("exceeds the remaining"));
  }

  @Test
  void acceptsCapacityExactlyAtRemainingLocationCapacity() {
    store.add("MWH.001", "ZWOLLE-002", 30, 0);

    useCase.create(warehouse("MWH.100", "ZWOLLE-002", 20, 20));

    assertNotNull(store.findByBusinessUnitCode("MWH.100"));
  }

  @Test
  void rejectsStockAboveCapacity() {
    assertTrue(failureMessage(warehouse("MWH.100", "AMSTERDAM-001", 10, 11)).contains("exceeds warehouse capacity"));
  }

  @Test
  void rejectsMissingFields() {
    failureMessage(warehouse(null, "AMSTERDAM-001", 10, 0));
    failureMessage(warehouse(" ", "AMSTERDAM-001", 10, 0));
    failureMessage(warehouse("MWH.100", null, 10, 0));
    failureMessage(warehouse("MWH.100", "AMSTERDAM-001", null, 0));
    failureMessage(warehouse("MWH.100", "AMSTERDAM-001", 0, 0));
    failureMessage(warehouse("MWH.100", "AMSTERDAM-001", 10, null));
    failureMessage(warehouse("MWH.100", "AMSTERDAM-001", 10, -1));
    assertThrows(WarehouseValidationException.class, () -> useCase.create(null));
    assertTrue(store.rows.isEmpty());
  }
}
