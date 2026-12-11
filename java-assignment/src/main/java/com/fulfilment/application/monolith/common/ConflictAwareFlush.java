package com.fulfilment.application.monolith.common;

import io.quarkus.hibernate.orm.panache.Panache;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.WebApplicationException;
import org.hibernate.StaleStateException;
import org.hibernate.exception.ConstraintViolationException;

/**
 * Flushes pending changes inside the resource method so that conflicts surface there as
 * 409 Conflict, instead of at commit time (after the method returned) as a generic 500:
 *
 * <ul>
 *   <li>a unique constraint violation (e.g. duplicate name), and
 *   <li>an optimistic lock failure: the row's {@code @Version} changed since it was read, i.e.
 *       another request saved it first (the UPDATE ... WHERE version = ? matched no rows).
 * </ul>
 *
 * The exception rolls the transaction back, so after-commit observers are not notified.
 */
public final class ConflictAwareFlush {

  private ConflictAwareFlush() {}

  public static void flush(String duplicateMessage, String concurrentChangeMessage) {
    try {
      Panache.getEntityManager().flush();
    } catch (PersistenceException e) {
      if (hasCause(e, OptimisticLockException.class) || hasCause(e, StaleStateException.class)) {
        throw new WebApplicationException(concurrentChangeMessage, 409);
      }
      if (hasCause(e, ConstraintViolationException.class)) {
        throw new WebApplicationException(duplicateMessage, 409);
      }
      throw e;
    }
  }

  private static boolean hasCause(Throwable e, Class<? extends Throwable> type) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (type.isInstance(t)) {
        return true;
      }
    }
    return false;
  }
}
