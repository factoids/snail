package dev.factoids.snail.http;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import io.helidon.http.RequestException;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.lang.invoke.MethodHandles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Provider
@Dependent
public final class GlobalExceptionMapper implements ExceptionMapper<Throwable> {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  @Override
  public Response toResponse(Throwable exception) {
    return switch (exception) {
      case WebApplicationException e
      when e.getResponse().getStatusInfo().getFamily() != Status.Family.SERVER_ERROR ->
        Response.fromResponse(e.getResponse())
            .entity(e.getMessage())
            .type(MediaType.TEXT_PLAIN_TYPE)
            .build();
      case WebApplicationException e -> serverError(e, e.getResponse());
      case ValueInstantiationException e
      when e.getCause() instanceof WebApplicationException cause -> toResponse(cause);
      case JsonMappingException _, JsonParseException _ ->
        Response.status(Status.BAD_REQUEST)
            .entity("Unable to process JSON")
            .type(MediaType.TEXT_PLAIN_TYPE)
            .build();
      case RequestException e ->
        Response.status(e.status().code())
            .entity(e.status().reasonPhrase())
            .type(MediaType.TEXT_PLAIN_TYPE)
            .build();
      default -> serverError(exception, Response.serverError().build());
    };
  }

  private static Response serverError(Throwable exception, Response response) {
    logger.atError().setCause(exception).log("failed to handle request");
    return Response.fromResponse(response)
        .entity(response.getStatusInfo().getReasonPhrase())
        .type(MediaType.TEXT_PLAIN_TYPE)
        .build();
  }
}
