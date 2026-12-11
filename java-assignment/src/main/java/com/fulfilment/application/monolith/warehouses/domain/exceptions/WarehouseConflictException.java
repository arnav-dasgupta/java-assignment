package com.fulfilment.application.monolith.warehouses.domain.exceptions;

/** The change conflicts with the current state, e.g. a concurrent change won the race. */
public class WarehouseConflictException extends RuntimeException {
  public WarehouseConflictException(String message) {
    super(message);
  }
}
