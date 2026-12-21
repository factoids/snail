package dev.factoids.snail.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReadDateFromJsonTest {

  private static final ObjectMapper MAPPER = new ObjectMapper()
      .registerModule(new SimpleModule().addDeserializer(Instant.class, new IsoInstantDeserializer()));

  record Holder(Instant at) {}

  @Test
  void happyPath() throws IOException {
    assertThat(read("\"2026-12-22T09:00:00Z\"")).isEqualTo(Instant.parse("2026-12-22T09:00:00Z"));
  }

  @Test
  void convertOffsetToUtc() throws IOException {
    assertThat(read("\"2026-12-22T11:00:00+02:00\"")).isEqualTo(Instant.parse("2026-12-22T09:00:00Z"));
  }

  @Test
  void rejectNumber() {
    assertRejected("1797877436");
    assertRejected("1797877436.5");
  }

  @Test
  void rejectNumberInString() {
    assertRejected("\"1797877436\"");
  }

  @Test
  void rejectDateWithoutOffset() {
    assertRejected("\"2026-12-22T09:00:00\"");
  }

  @Test
  void rejectOtherJsonTypes() {
    assertRejected("true");
    assertRejected("{}");
    assertRejected("[\"2026-12-22T09:00:00Z\"]");
  }

  private static Instant read(String value) throws IOException {
    return MAPPER.readValue("{\"at\":" + value + "}", Holder.class).at();
  }

  private static void assertRejected(String value) {
    assertThatThrownBy(() -> read(value)).isInstanceOf(JsonMappingException.class);
  }
}
