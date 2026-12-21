package dev.factoids.snail.job;

import dev.factoids.snail.auth.Authorizer;
import dev.factoids.snail.auth.User;
import dev.factoids.snail.util.ApiValidator;
import dev.factoids.snail.util.IdempotencyKey;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Path("/api/v1/jobs")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
public class JobResource {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  private final Authorizer authorizer;
  private final Validator validator;
  private final JobDao jobDao;

  @Inject
  public JobResource(Authorizer authorizer, Validator validator, JobDao jobDao) {
    this.authorizer = authorizer;
    this.validator = validator;
    this.jobDao = jobDao;
  }

  @POST
  public Response schedule(
      @Context User user, @HeaderParam("Idempotency-Key") IdempotencyKey idempotencyKey, JobRequest request) {
    authorizer.authorize(user);
    ApiValidator.notNull(idempotencyKey, "Idempotency-Key header must not be empty");
    ApiValidator.notNull(request, "Request body must not be empty");
    validator.validate(request.payload());
    Optional<Long> jobId = jobDao.store(idempotencyKey, request.scheduledAt(), request.payload());
    if (jobId.isEmpty()) {
      return Response.status(Response.Status.CONFLICT)
          .entity(Map.of("job_id", jobDao.findId(idempotencyKey)))
          .build();
    }
    logger.info("scheduled job with jobId={} scheduledAt={}", jobId.get(), request.scheduledAt());
    return Response.ok(Map.of("job_id", jobId.get())).build();
  }

  @GET
  @Path("/{id}")
  public JobStatus status(@Context User user, @PathParam("id") long id) {
    authorizer.authorize(user);
    return jobDao.findStatus(id).orElseThrow(() -> new NotFoundException("job %d not found".formatted(id)));
  }
}
