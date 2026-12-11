package com.fulfilment.application.monolith.warehouses.domain.exceptions;

/** A business rule or input validation was violated. */
public class WarehouseValidationException extends RuntimeException {
  public WarehouseValidationException(String message) {
    super(message);
  }
}
