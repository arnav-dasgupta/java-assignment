package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import com.warehouse.api.WarehouseResource;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;

/**
 * The OpenAPI spec declares 201 for warehouse creation, but the generated interface returns the
 * bean directly (which defaults to 200) and annotations on the implementing method are ignored.
 * This filter upgrades a successful create response to 201 Created.
 */
@Provider
public class WarehouseCreatedStatusFilter implements ContainerResponseFilter {

  @Context ResourceInfo resourceInfo;

  @Override
  public void filter(ContainerRequestContext request, ContainerResponseContext response) {
    if (resourceInfo == null || resourceInfo.getResourceMethod() == null) {
      return;
    }
    boolean isCreate =
        WarehouseResource.class.isAssignableFrom(resourceInfo.getResourceClass())
            && "createANewWarehouseUnit".equals(resourceInfo.getResourceMethod().getName());
    if (isCreate && response.getStatus() == Response.Status.OK.getStatusCode()) {
      response.setStatus(Response.Status.CREATED.getStatusCode());
    }
  }
}
