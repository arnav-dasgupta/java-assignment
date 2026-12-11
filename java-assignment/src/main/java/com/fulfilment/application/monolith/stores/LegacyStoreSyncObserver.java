package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Propagates Store changes to the legacy system only after the transaction that changed them has
 * been successfully committed. If the transaction rolls back, nothing is sent.
 */
@ApplicationScoped
public class LegacyStoreSyncObserver {

  private static final Logger LOGGER = Logger.getLogger(LegacyStoreSyncObserver.class);

  @Inject LegacyStoreManagerGateway legacyStoreManagerGateway;

  void onStoreChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) StoreChangedEvent event) {
    try {
      switch (event.type()) {
        case CREATED -> legacyStoreManagerGateway.createStoreOnLegacySystem(event.toStore());
        case UPDATED -> legacyStoreManagerGateway.updateStoreOnLegacySystem(event.toStore());
      }
      LOGGER.infof(
          "Synced store %d (version %d, %s) to the legacy system",
          event.id(), event.version(), event.type());
    } catch (RuntimeException e) {
      // The DB change is already committed; a failure here must not turn into an error response.
      LOGGER.errorf(e, "Failed to sync store %d to the legacy system", event.id());
    }
  }
}
