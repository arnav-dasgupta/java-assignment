package com.fulfilment.application.monolith.products;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.math.BigDecimal;

@Entity
@Cacheable
public class Product {

  @Id @GeneratedValue public Long id;

  @Column(length = 40, unique = true)
  public String name;

  @Column(nullable = true)
  public String description;

  @Column(precision = 10, scale = 2, nullable = true)
  public BigDecimal price;

  public int stock;

  /** Optimistic locking, see {@code Store#version}. */
  @Version
  @JsonProperty(access = JsonProperty.Access.READ_ONLY)
  public long version;

  public Product() {}

  public Product(String name) {
    this.name = name;
  }
}
