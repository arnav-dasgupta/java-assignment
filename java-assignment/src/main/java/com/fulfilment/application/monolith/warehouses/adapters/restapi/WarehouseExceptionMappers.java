package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import com.fulfilment.application.monolith.common.ErrorResponses;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseConflictException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Maps warehouse domain exceptions to the HTTP statuses declared in the OpenAPI spec. */
public final class WarehouseExceptionMappers {

  private WarehouseExceptionMappers() {}

  @Provider
  public static class ValidationMapper implements ExceptionMapper<WarehouseValidationException> {
    @Inject ErrorResponses errorResponses;

    @Override
    public Response toResponse(WarehouseValidationException exception) {
      return errorResponses.build(400, exception).build();
    }
  }

  @Provider
  public static class NotFoundMapper implements ExceptionMapper<WarehouseNotFoundException> {
    @Inject ErrorResponses errorResponses;

    @Override
    public Response toResponse(WarehouseNotFoundException exception) {
      return errorResponses.build(404, exception).build();
    }
  }

  @Provider
  public static class ConflictMapper implements ExceptionMapper<WarehouseConflictException> {
    @Inject ErrorResponses errorResponses;

    @Override
    public Response toResponse(WarehouseConflictException exception) {
      return errorResponses.build(409, exception).build();
    }
  }
}
