package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.common.DatabaseLocks;
import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.WebApplicationException;
import java.time.LocalDateTime;
import java.util.List;
import org.jboss.logging.Logger;

@ApplicationScoped
public class FulfilmentService {

  private static final Logger LOGGER = Logger.getLogger(FulfilmentService.class);

  @Inject FulfilmentAssignmentRepository repository;

  @Inject ProductRepository productRepository;

  @Inject WarehouseStore warehouseStore;

  @Inject DatabaseLocks databaseLocks;

  @Transactional
  public FulfilmentAssignment assign(Long productId, Long storeId, String warehouseBusinessUnitCode) {
    if (productId == null || storeId == null || warehouseBusinessUnitCode == null
        || warehouseBusinessUnitCode.isBlank()) {
      throw new WebApplicationException(
          "productId, storeId and warehouseBusinessUnitCode are required.", 400);
    }

    // Lock order everywhere: location -> store -> warehouse.
    // The store lock serialises rules 1 and 2 (per store); the warehouse lock serialises rule 3
    // (per warehouse) and stops the warehouse being archived while we assign to it.
    databaseLocks.applyLockTimeout();
    Store store = Store.findById(storeId, LockModeType.PESSIMISTIC_WRITE);
    if (store == null) {
      throw new WebApplicationException("Store with id of " + storeId + " does not exist.", 404);
    }
    Product product = productRepository.findById(productId);
    if (product == null) {
      throw new WebApplicationException("Product with id of " + productId + " does not exist.", 404);
    }
    if (warehouseStore.findByBusinessUnitCodeForUpdate(warehouseBusinessUnitCode) == null) {
      throw new WebApplicationException(
          "No active warehouse with business unit code '" + warehouseBusinessUnitCode + "'.", 404);
    }

    List<FulfilmentRules.Assignment> existing =
        repository.findRelevantFor(storeId, warehouseBusinessUnitCode).stream()
            .map(FulfilmentService::toRuleView)
            .toList();
    try {
      FulfilmentRules.validate(
          new FulfilmentRules.Assignment(productId, storeId, warehouseBusinessUnitCode), existing);
    } catch (FulfilmentRules.RuleViolation e) {
      throw new WebApplicationException(e.getMessage(), 409);
    }

    FulfilmentAssignment assignment = new FulfilmentAssignment();
    assignment.product = product;
    assignment.store = store;
    assignment.warehouseBusinessUnitCode = warehouseBusinessUnitCode;
    assignment.createdAt = LocalDateTime.now();
    repository.persist(assignment);
    LOGGER.infof(
        "Warehouse %s now fulfils product %d for store %d",
        warehouseBusinessUnitCode, productId, storeId);
    return assignment;
  }

  @Transactional
  public void unassign(Long id) {
    if (!repository.deleteById(id)) {
      throw new WebApplicationException("Fulfilment assignment " + id + " does not exist.", 404);
    }
    LOGGER.infof("Removed fulfilment assignment %d", id);
  }

  public List<FulfilmentAssignment> list(Long storeId, String warehouseBusinessUnitCode) {
    if (storeId != null) {
      return repository.findByStore(storeId);
    }
    if (warehouseBusinessUnitCode != null) {
      return repository.findByWarehouse(warehouseBusinessUnitCode);
    }
    return repository.listAll();
  }

  private static FulfilmentRules.Assignment toRuleView(FulfilmentAssignment a) {
    return new FulfilmentRules.Assignment(a.product.id, a.store.id, a.warehouseBusinessUnitCode);
  }
}
