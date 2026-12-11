package com.fulfilment.application.monolith.common;

import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.sql.SQLException;

/**
 * Database exceptions: a lock wait that timed out (SQLSTATE 55P03) or a deadlock (40P01) means
 * another transaction holds the resource, so the request can be retried: 503 with Retry-After.
 * Anything else keeps the previous behaviour (500).
 */
@Provider
public class LockTimeoutExceptionMapper implements ExceptionMapper<PersistenceException> {


  @Inject ErrorResponses errorResponses;

  @Override
  public Response toResponse(PersistenceException exception) {
    if (!isLockFailure(exception)) {
      return errorResponses.build(500, exception).build();
    }
    return errorResponses
        .build(503, exception, "The resource is being changed by another request. Please retry.")
        .header("Retry-After", "1")
        .build();
  }

  static boolean isLockFailure(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t instanceof SQLException sql
          && ("55P03".equals(sql.getSQLState()) || "40P01".equals(sql.getSQLState()))) {
        return true;
      }
    }
    return false;
  }
}
