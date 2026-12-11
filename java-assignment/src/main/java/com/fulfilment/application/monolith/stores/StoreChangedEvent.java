package com.fulfilment.application.monolith.stores;

/**
 * Fired when a Store is created or updated. Carries an immutable snapshot of the persisted state so
 * the observer never touches a (possibly detached) managed entity.
 *
 * <p>{@code version} is the store's optimistic-lock version after this change. A receiver can use it
 * to ignore updates that arrive out of order (anything not newer than the last version applied).
 */
public record StoreChangedEvent(
    Type type, Long id, String name, int quantityProductsInStock, long version) {

  public enum Type {
    CREATED,
    UPDATED
  }

  static StoreChangedEvent of(Type type, Store store) {
    return new StoreChangedEvent(
        type, store.id, store.name, store.quantityProductsInStock, store.version);
  }

  Store toStore() {
    Store store = new Store(name);
    store.id = id;
    store.quantityProductsInStock = quantityProductsInStock;
    store.version = version;
    return store;
  }
}
