package com.fulfilment.application.monolith.warehouses.adapters.database;

import com.fulfilment.application.monolith.common.DatabaseLocks;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseConflictException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;

@ApplicationScoped
public class WarehouseRepository implements WarehouseStore, PanacheRepository<DbWarehouse> {

  @Inject DatabaseLocks databaseLocks;

  /** Returns only active (non-archived) warehouses. */
  @Override
  public List<Warehouse> getAll() {
    return this.list("archivedAt is null").stream().map(DbWarehouse::toWarehouse).toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    DbWarehouse entity = new DbWarehouse();
    entity.copyFrom(warehouse);
    persist(entity);
    flushOrConflict(warehouse.businessUnitCode);
    warehouse.id = entity.id;
  }

  /** Updates the currently active warehouse identified by the business unit code. */
  @Override
  public void update(Warehouse warehouse) {
    DbWarehouse entity = findActiveEntity(warehouse.businessUnitCode);
    if (entity == null) {
      throw new IllegalStateException(
          "No active warehouse with business unit code " + warehouse.businessUnitCode);
    }
    entity.copyFrom(warehouse);
    // Flush now: Hibernate runs inserts before updates on flush, so without this a replacement's
    // new active row would be inserted before the old one is archived and hit the unique index.
    flush();
  }

  @Override
  public void remove(Warehouse warehouse) {
    DbWarehouse entity = findActiveEntity(warehouse.businessUnitCode);
    if (entity != null) {
      delete(entity);
    }
  }

  /** Returns the active warehouse for the given business unit code, or null. */
  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    DbWarehouse entity = findActiveEntity(buCode);
    return entity == null ? null : entity.toWarehouse();
  }

  @Override
  public Warehouse findByBusinessUnitCodeForUpdate(String buCode) {
    databaseLocks.applyLockTimeout();
    DbWarehouse entity =
        find("businessUnitCode = ?1 and archivedAt is null", buCode)
            .withLock(LockModeType.PESSIMISTIC_WRITE) // SELECT ... FOR UPDATE
            .firstResult();
    return entity == null ? null : entity.toWarehouse();
  }

  @Override
  public void lockLocation(String locationIdentifier) {
    databaseLocks.lockKey(DatabaseLocks.LOCATION_LOCK_NAMESPACE, locationIdentifier);
  }

  /**
   * Flushes so that a violation of the "one active warehouse per business unit code" index
   * (warehouse_active_bu_uk, see import.sql) is reported here as a conflict instead of a generic
   * error at commit time. This is the backstop for concurrent creates the locks don't serialise.
   */
  private void flushOrConflict(String buCode) {
    try {
      flush();
    } catch (PersistenceException e) {
      for (Throwable t = e; t != null; t = t.getCause()) {
        if (t instanceof ConstraintViolationException) {
          throw new WarehouseConflictException(
              "An active warehouse with business unit code '" + buCode + "' already exists.");
        }
      }
      throw e;
    }
  }

  /** Returns the active warehouse with the given database id, or null. */
  public Warehouse findActiveById(Long id) {
    return find("id = ?1 and archivedAt is null", id)
        .firstResultOptional()
        .map(DbWarehouse::toWarehouse)
        .orElse(null);
  }

  private DbWarehouse findActiveEntity(String buCode) {
    return find("businessUnitCode = ?1 and archivedAt is null", buCode).firstResult();
  }
}
