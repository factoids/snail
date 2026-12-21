package dev.factoids.examples.letters;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.factoids.snail.job.Job;
import dev.factoids.snail.job.Worker;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.lang.invoke.MethodHandles;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApplicationScoped
public class LetterWorker implements Worker {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  private final ObjectMapper mapper;
  private final String sender;

  @Inject
  public LetterWorker(ObjectMapper mapper, @ConfigProperty(name = "letters.sender") String sender) {
    this.mapper = mapper;
    this.sender = sender;
  }

  @Override
  public void execute(Job job) {
    Letter letter = mapper.convertValue(job.payload(), Letter.class);
    logger.info("sending letter {} from {} to {}", job.id(), sender, letter.recipient());
  }
}
