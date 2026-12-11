package com.fulfilment.application.monolith.stores;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;

/** Plain unit tests for the legacy gateway and the after-commit observer's error handling. */
public class LegacyStoreSyncTest {

  private static Store store(long id, String name) {
    Store store = new Store(name);
    store.id = id;
    store.quantityProductsInStock = 3;
    return store;
  }

  @Test
  void gatewaySendsStoresWithShortNames() {
    // the store name used to be the temp-file prefix, which must be at least 3 characters
    LegacyStoreManagerGateway gateway = new LegacyStoreManagerGateway();

    assertDoesNotThrow(() -> gateway.createStoreOnLegacySystem(store(1, "AB")));
    assertDoesNotThrow(() -> gateway.updateStoreOnLegacySystem(store(1, "X")));
  }

  @Test
  void observerDoesNotFailTheRequestWhenTheLegacySystemFails() {
    // the database change is already committed; a legacy failure is logged, not thrown
    int[] attempts = {0};
    LegacyStoreSyncObserver observer = new LegacyStoreSyncObserver();
    observer.legacyStoreManagerGateway =
        new LegacyStoreManagerGateway() {
          @Override
          public void updateStoreOnLegacySystem(Store store) {
            attempts[0]++;
            throw new UncheckedIOException("legacy system down", new IOException("down"));
          }
        };

    assertDoesNotThrow(
        () ->
            observer.onStoreChanged(
                new StoreChangedEvent(StoreChangedEvent.Type.UPDATED, 7L, "TONSTAD", 3, 2)));
    assertEquals(1, attempts[0]);
  }
}
