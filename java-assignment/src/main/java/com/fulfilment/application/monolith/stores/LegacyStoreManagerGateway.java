package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jboss.logging.Logger;

/**
 * Simulates the integration with the legacy store system by writing the store to a temporary file.
 * Failures are thrown (not swallowed), so the caller can tell that the sync did not happen.
 */
@ApplicationScoped
public class LegacyStoreManagerGateway {

  private static final Logger LOGGER = Logger.getLogger(LegacyStoreManagerGateway.class);

  public void createStoreOnLegacySystem(Store store) {
    writeToFile("Store created.", store);
  }

  public void updateStoreOnLegacySystem(Store store) {
    writeToFile("Store updated.", store);
  }

  private void writeToFile(String action, Store store) {
    String content =
        action
            + " [ name ="
            + store.name
            + " ] [ items on stock ="
            + store.quantityProductsInStock
            + "]";
    Path tempFile = null;
    try {
      // fixed prefix: Files.createTempFile requires at least 3 characters
      tempFile = Files.createTempFile("legacy-store-", ".txt");
      Files.writeString(tempFile, content, StandardCharsets.UTF_8);
      LOGGER.debugf("Sent to legacy system: %s", Files.readString(tempFile));
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to send store " + store.id + " to the legacy system", e);
    } finally {
      if (tempFile != null) {
        try {
          Files.deleteIfExists(tempFile);
        } catch (IOException e) {
          LOGGER.warnf(e, "Could not delete temporary file %s", tempFile);
        }
      }
    }
  }
}
