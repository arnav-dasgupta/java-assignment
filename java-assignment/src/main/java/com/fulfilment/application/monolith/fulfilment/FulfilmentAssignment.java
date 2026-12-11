package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.stores.Store;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * States that a Warehouse fulfils a Product for a Store.
 *
 * <p>The warehouse is referenced by its Business Unit Code rather than by row id: when a warehouse
 * is replaced, the new one takes over the same code, so its fulfilment assignments carry over.
 */
@Entity
@Table(
    name = "fulfilment_assignment",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"product_id", "store_id", "warehouseBusinessUnitCode"}))
public class FulfilmentAssignment {

  @Id @GeneratedValue public Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "product_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  public Product product;

  @ManyToOne(optional = false)
  @JoinColumn(name = "store_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  public Store store;

  @Column(nullable = false)
  public String warehouseBusinessUnitCode;

  public LocalDateTime createdAt;
}
