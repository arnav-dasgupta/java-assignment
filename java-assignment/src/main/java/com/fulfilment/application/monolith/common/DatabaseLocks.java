package com.fulfilment.application.monolith.common;

import io.quarkus.hibernate.orm.panache.Panache;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Database-level locking helpers (PostgreSQL). All locks taken here are held by the database until
 * the current transaction commits or rolls back, so they work across application instances and,
 * unlike {@code synchronized}, are still held while the transaction commits.
 */
@ApplicationScoped
public class DatabaseLocks {

  /** Namespace for advisory locks taken on location identifiers. */
  public static final int LOCATION_LOCK_NAMESPACE = 1001;

  @ConfigProperty(name = "app.lock-timeout", defaultValue = "5s")
  Duration lockTimeout;

  /**
   * Limits how long any lock in the current transaction may be waited for. When exceeded,
   * PostgreSQL fails the statement (SQLSTATE 55P03), which is mapped to 503 Service Unavailable.
   * Must be called inside a transaction ({@code SET LOCAL} lasts until the transaction ends).
   */
  public void applyLockTimeout() {
    // SET does not accept bind parameters; the value is a number we control.
    Panache.getEntityManager()
        .createNativeQuery("SET LOCAL lock_timeout = '" + lockTimeout.toMillis() + "ms'")
        .executeUpdate();
  }

  /**
   * Takes a transaction-scoped advisory lock for the given key. Used where there is no row to lock
   * (locations are not stored in the database). Hash collisions only cause extra waiting.
   */
  public void lockKey(int namespace, String key) {
    applyLockTimeout();
    Panache.getEntityManager()
        .createNativeQuery("SELECT 1 FROM pg_advisory_xact_lock(?1, hashtext(?2))")
        .setParameter(1, namespace)
        .setParameter(2, key)
        .getSingleResult();
  }
}
