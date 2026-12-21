package dev.factoids.snail.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import dev.factoids.snail.auth.FakeJwt;
import io.helidon.microprofile.testing.AddBean;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.Test;

@HelidonTest
@AddBean(CustomiseJacksonTest.AppModules.class)
@AddBean(CustomiseJacksonTest.LetterResource.class)
class CustomiseJacksonTest {

  @Inject
  WebTarget target;

  @Inject
  ObjectMapper mapper;

  @Test
  void happyPath() {
    String json = target.path("/letter")
        .request(MediaType.APPLICATION_JSON)
        .header(HttpHeaders.AUTHORIZATION, FakeJwt.bearer())
        .get(String.class);

    assertThat(json).isEqualTo("{\"recipient_name\":\"coco\",\"greeting\":\"HELLO\"}");
  }

  @Test
  void injectSameMapper() {
    assertThat(mapper.getRegisteredModuleIds()).contains("shouting");
    assertThatThrownBy(() -> mapper.readTree("{\"a\":1,\"a\":2}"))
        .isInstanceOf(JsonParseException.class)
        .hasMessageContaining("Duplicate field 'a'");
  }

  @Test
  void readAndWriteDatesAndDurations() throws JsonProcessingException {
    Delivery delivery = new Delivery(Instant.parse("2026-12-20T10:15:30Z"), Duration.ofMinutes(5));

    String json = mapper.writeValueAsString(delivery);

    assertThat(json).isEqualTo("{\"due_at\":\"2026-12-20T10:15:30Z\",\"retry_after\":\"PT5M\"}");
    assertThat(mapper.readValue(json, Delivery.class)).isEqualTo(delivery);
  }

  @Test
  void rejectDateAsNumber() {
    assertThatThrownBy(() -> mapper.readValue("{\"due_at\":1797877436}", Delivery.class))
        .isInstanceOf(JsonMappingException.class);
  }

  record Shout(String text) {}

  record Letter(String recipientName, Shout greeting) {}

  record Delivery(Instant dueAt, Duration retryAfter) {}

  public static class AppModules {
    @Produces
    Module shouting() {
      return new SimpleModule("shouting").addSerializer(Shout.class, new JsonSerializer<>() {
        @Override
        public void serialize(Shout value, JsonGenerator generator, SerializerProvider provider)
            throws IOException {
          generator.writeString(value.text().toUpperCase(Locale.ROOT));
        }
      });
    }
  }

  @Path("/letter")
  public static class LetterResource {
    @GET
    @jakarta.ws.rs.Produces(MediaType.APPLICATION_JSON)
    public Letter letter() {
      return new Letter("coco", new Shout("hello"));
    }
  }
}
