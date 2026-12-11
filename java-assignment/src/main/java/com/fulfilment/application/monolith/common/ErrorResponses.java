package com.fulfilment.application.monolith.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Builds the JSON error body used by every endpoint:
 * {@code {"exceptionType": "...", "code": 404, "error": "..."}} ({@code error} is omitted when
 * there is no message). Shared by all exception mappers so the format is defined once.
 */
@ApplicationScoped
public class ErrorResponses {

  @Inject ObjectMapper objectMapper;

  /** Uses the exception's own message. */
  public Response.ResponseBuilder build(int code, Throwable exception) {
    return build(code, exception, exception.getMessage());
  }

  public Response.ResponseBuilder build(int code, Throwable exception, String message) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("exceptionType", exception.getClass().getName());
    body.put("code", code);
    if (message != null) {
      body.put("error", message);
    }
    return Response.status(code).type(MediaType.APPLICATION_JSON).entity(body);
  }
}
