package com.fulfilment.application.monolith.stores;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test replacement for the legacy gateway. For every call it records whether the store data it
 * received was already committed, by reading it back in a brand-new transaction.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class RecordingLegacyStoreManagerGateway extends LegacyStoreManagerGateway {

  public record Call(
      String operation, Long id, String name, int stock, long version, boolean committed) {}

  // accessed through methods: field access on the CDI client proxy would not reach the instance
  private final List<Call> calls = new CopyOnWriteArrayList<>();

  public List<Call> calls() {
    return List.copyOf(calls);
  }

  public void reset() {
    calls.clear();
  }

  @Override
  public void createStoreOnLegacySystem(Store store) {
    record("create", store);
  }

  @Override
  public void updateStoreOnLegacySystem(Store store) {
    record("update", store);
  }

  private void record(String operation, Store store) {
    boolean committed =
        QuarkusTransaction.requiringNew()
            .call(
                () -> {
                  Store persisted = Store.findById(store.id);
                  return persisted != null
                      && persisted.name.equals(store.name)
                      && persisted.quantityProductsInStock == store.quantityProductsInStock
                      && persisted.version == store.version;
                });
    calls.add(
        new Call(
            operation,
            store.id,
            store.name,
            store.quantityProductsInStock,
            store.version,
            committed));
  }
}
