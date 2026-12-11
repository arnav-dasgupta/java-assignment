package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.location.LocationGateway;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ReplaceWarehouseUseCaseTest {

  private InMemoryWarehouseStore store;
  private ReplaceWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryWarehouseStore();
    useCase = new ReplaceWarehouseUseCase(store, new LocationGateway());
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
    return assertThrows(WarehouseValidationException.class, () -> useCase.replace(w)).getMessage();
  }

  @Test
  void archivesOldAndCreatesNewWithSameBusinessUnitCode() {
    store.add("MWH.001", "ZWOLLE-001", 30, 10);

    useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 40, 10));

    List<Warehouse> rows = store.allRowsFor("MWH.001");
    assertEquals(2, rows.size());
    assertNotNull(rows.get(0).archivedAt);
    assertNull(rows.get(1).archivedAt);
    assertEquals(40, rows.get(1).capacity);
    assertNotNull(rows.get(1).createdAt);
  }

  @Test
  void replacedWarehouseDoesNotCountTowardsLocationLimits() {
    // ZWOLLE-001 allows a single warehouse with max capacity 40
    store.add("MWH.001", "ZWOLLE-001", 40, 10);

    useCase.replace(warehouse("MWH.001", "ZWOLLE-001", 40, 10));

    assertEquals(40, store.findByBusinessUnitCode("MWH.001").capacity);
  }

  @Test
  void canMoveToAnotherLocation() {
    store.add("MWH.001", "ZWOLLE-001", 40, 10);

    useCase.replace(warehouse("MWH.001", "AMSTERDAM-001", 80, 10));

    assertEquals("AMSTERDAM-001", store.findByBusinessUnitCode("MWH.001").location);
  }

  @Test
  void rejectsWhenWarehouseToReplaceDoesNotExist() {
    assertThrows(
        WarehouseNotFoundException.class,
        () -> useCase.replace(warehouse("MWH.404", "ZWOLLE-001", 10, 0)));
  }

  @Test
  void rejectsUnknownLocation() {
    store.add("MWH.001", "ZWOLLE-001", 30, 10);

    assertTrue(failureMessage(warehouse("MWH.001", "NOWHERE-001", 30, 10)).contains("not valid"));
  }

  @Test
  void rejectsWhenTargetLocationIsFull() {
    store.add("MWH.001", "ZWOLLE-001", 30, 10);
    store.add("MWH.002", "TILBURG-001", 30, 10); // TILBURG-001 allows 1 warehouse

    assertTrue(failureMessage(warehouse("MWH.001", "TILBURG-001", 30, 10)).contains("Maximum number"));
  }

  @Test
  void rejectsCapacityAboveLocationMax() {
    store.add("MWH.001", "ZWOLLE-001", 30, 10);

    assertTrue(failureMessage(warehouse("MWH.001", "ZWOLLE-001", 41, 10)).contains("exceeds the remaining"));
  }

  @Test
  void rejectsCapacityThatCannotAccommodateOldStock() {
    store.add("MWH.001", "AMSTERDAM-001", 50, 30);

    assertTrue(failureMessage(warehouse("MWH.001", "AMSTERDAM-001", 20, 30)).contains("cannot accommodate"));
  }

  @Test
  void rejectsStockMismatch() {
    store.add("MWH.001", "AMSTERDAM-001", 50, 30);

    assertTrue(failureMessage(warehouse("MWH.001", "AMSTERDAM-001", 50, 29)).contains("must match"));
  }

  @Test
  void failedReplacementLeavesOldWarehouseActive() {
    store.add("MWH.001", "AMSTERDAM-001", 50, 30);

    failureMessage(warehouse("MWH.001", "AMSTERDAM-001", 50, 29));

    assertEquals(1, store.allRowsFor("MWH.001").size());
    assertNull(store.findByBusinessUnitCode("MWH.001").archivedAt);
  }
}
