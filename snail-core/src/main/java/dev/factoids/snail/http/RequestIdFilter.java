package dev.factoids.snail.http;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.ext.Provider;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;

@Provider
@Dependent
@PreMatching
@Priority(0)
public final class RequestIdFilter implements ContainerRequestFilter, ContainerResponseFilter {

  private static final String REQUEST_ID = "X-Request-Id";
  private static final String MDC_KEY = "request_id";
  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  @Override
  public void filter(ContainerRequestContext request) {
    String requestId = request.getHeaderString(REQUEST_ID);
    if (requestId == null || !VALID.matcher(requestId).matches()) {
      requestId = UUID.randomUUID().toString().replace("-", "");
    }
    MDC.put(MDC_KEY, requestId);
  }

  @Override
  public void filter(ContainerRequestContext request, ContainerResponseContext response) {
    response.getHeaders().putSingle(REQUEST_ID, MDC.get(MDC_KEY));
    MDC.clear();
  }
}
