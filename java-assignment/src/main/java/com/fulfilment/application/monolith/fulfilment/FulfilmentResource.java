package com.fulfilment.application.monolith.fulfilment;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Associates Warehouses as fulfilment units of Products for Stores.
 *
 * <ul>
 *   <li>POST /fulfilment {productId, storeId, warehouseBusinessUnitCode} → 201, 400, 404, 409
 *   <li>GET /fulfilment[?storeId=..|?warehouseBusinessUnitCode=..]
 *   <li>DELETE /fulfilment/{id} → 204, 404
 * </ul>
 */
@Path("fulfilment")
@ApplicationScoped
@Produces("application/json")
@Consumes("application/json")
public class FulfilmentResource {

  public record AssignmentRequest(Long productId, Long storeId, String warehouseBusinessUnitCode) {}

  public record AssignmentResponse(
      Long id,
      Long productId,
      Long storeId,
      String warehouseBusinessUnitCode,
      LocalDateTime createdAt) {

    static AssignmentResponse of(FulfilmentAssignment a) {
      return new AssignmentResponse(
          a.id, a.product.id, a.store.id, a.warehouseBusinessUnitCode, a.createdAt);
    }
  }

  @Inject FulfilmentService service;

  @GET
  public List<AssignmentResponse> list(
      @QueryParam("storeId") Long storeId,
      @QueryParam("warehouseBusinessUnitCode") String warehouseBusinessUnitCode) {
    return service.list(storeId, warehouseBusinessUnitCode).stream()
        .map(AssignmentResponse::of)
        .toList();
  }

  @POST
  public Response assign(AssignmentRequest request) {
    if (request == null) {
      throw new WebApplicationException("Request body is required.", 400);
    }
    FulfilmentAssignment created =
        service.assign(request.productId(), request.storeId(), request.warehouseBusinessUnitCode());
    return Response.status(201).entity(AssignmentResponse.of(created)).build();
  }

  @DELETE
  @Path("{id}")
  public Response unassign(@PathParam("id") Long id) {
    service.unassign(id);
    return Response.noContent().build();
  }
}
