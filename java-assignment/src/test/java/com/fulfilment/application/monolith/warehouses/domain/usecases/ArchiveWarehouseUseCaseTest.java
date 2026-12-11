package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ArchiveWarehouseUseCaseTest {

  private InMemoryWarehouseStore store;
  private ArchiveWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = new InMemoryWarehouseStore();
    useCase = new ArchiveWarehouseUseCase(store);
  }

  @Test
  void archivesActiveWarehouse() {
    Warehouse w = store.add("MWH.001", "ZWOLLE-001", 30, 10);

    useCase.archive(w);

    assertNull(store.findByBusinessUnitCode("MWH.001"));
    assertNotNull(store.allRowsFor("MWH.001").get(0).archivedAt);
    assertTrue(store.getAll().isEmpty());
  }

  @Test
  void rejectsArchivingTwice() {
    Warehouse w = store.add("MWH.001", "ZWOLLE-001", 30, 10);
    useCase.archive(w);

    assertThrows(WarehouseNotFoundException.class, () -> useCase.archive(w));
  }

  @Test
  void rejectsUnknownWarehouse() {
    Warehouse w = new Warehouse();
    w.businessUnitCode = "MWH.404";

    assertThrows(WarehouseNotFoundException.class, () -> useCase.archive(w));
    assertThrows(WarehouseNotFoundException.class, () -> useCase.archive(null));
  }
}
