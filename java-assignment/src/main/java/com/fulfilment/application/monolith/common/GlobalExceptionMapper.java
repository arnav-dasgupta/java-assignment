package com.fulfilment.application.monolith.common;

import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/**
 * Fallback mapper for every endpoint: a {@link WebApplicationException} keeps its status, anything
 * else becomes 500. More specific mappers (warehouse domain exceptions, database lock failures) take
 * precedence for their exception types.
 *
 * <p>Replaces the identical {@code ErrorMapper} classes that were nested in {@code ProductResource}
 * and {@code StoreResource}. Both were registered globally for {@code Exception}, so only one of
 * them was ever used.
 */
@Provider
public class GlobalExceptionMapper implements ExceptionMapper<Exception> {

  @Inject ErrorResponses errorResponses;

  @Override
  public Response toResponse(Exception exception) {
    int code = 500;
    if (exception instanceof WebApplicationException webApplicationException) {
      code = webApplicationException.getResponse().getStatus();
    }
    return errorResponses.build(code, exception).build();
  }
}
