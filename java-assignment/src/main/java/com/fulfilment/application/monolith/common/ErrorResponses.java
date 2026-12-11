package com.fulfilment.application.monolith.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

/**
 * Builds the JSON error body used by every endpoint:
 * {@code {"exceptionType": "...", "code": 404, "error": "..."}} ({@code error} is omitted when
 * there is no message). Shared by all exception mappers so the format, and how errors are logged,
 * are defined once.
 *
 * <p>Logging by status: 4xx are normal client errors (INFO, one line); 503 means "retry"
 * (WARN, one line); any other 5xx is a bug or outage (ERROR, with stack trace).
 */
@ApplicationScoped
public class ErrorResponses {

  private static final Logger LOGGER = Logger.getLogger(ErrorResponses.class);

  @Inject ObjectMapper objectMapper;

  /** Uses the exception's own message. */
  public Response.ResponseBuilder build(int code, Throwable exception) {
    return build(code, exception, exception.getMessage());
  }

  public Response.ResponseBuilder build(int code, Throwable exception, String message) {
    log(code, exception, message);

    ObjectNode body = objectMapper.createObjectNode();
    body.put("exceptionType", exception.getClass().getName());
    body.put("code", code);
    if (message != null) {
      body.put("error", message);
    }
    return Response.status(code).type(MediaType.APPLICATION_JSON).entity(body);
  }

  private static void log(int code, Throwable exception, String message) {
    if (code < 500) {
      LOGGER.infof("Request rejected with %d: %s", code, message);
    } else if (code == 503) {
      LOGGER.warnf("Request failed with 503 (retryable): %s", message);
    } else {
      LOGGER.errorf(exception, "Request failed with %d", code);
    }
  }
}
