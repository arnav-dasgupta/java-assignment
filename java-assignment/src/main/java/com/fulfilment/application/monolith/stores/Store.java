package com.fulfilment.application.monolith.stores;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Version;

@Entity
@Cacheable
public class Store extends PanacheEntity {

  @Column(length = 40, unique = true)
  public String name;

  public int quantityProductsInStock;

  /**
   * Optimistic locking: incremented by Hibernate on every update, and checked by it
   * (UPDATE ... WHERE id = ? AND version = ?), so a concurrent save can't be silently overwritten.
   * Returned to clients, but never taken from a request body.
   */
  @Version
  @JsonProperty(access = JsonProperty.Access.READ_ONLY)
  public long version;

  public Store() {}

  public Store(String name) {
    this.name = name;
  }
}
