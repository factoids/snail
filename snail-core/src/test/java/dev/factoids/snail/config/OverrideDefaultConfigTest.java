package dev.factoids.snail.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigValue;
import org.eclipse.microprofile.config.spi.ConfigProviderResolver;
import org.junit.jupiter.api.Test;

class OverrideDefaultConfigTest {

  @Test
  void happyPath() {
    Config config = ConfigProviderResolver.instance()
        .getBuilder()
        .forClassLoader(OverrideDefaultConfigTest.class.getClassLoader())
        .addDefaultSources()
        .build();

    ConfigValue maxPayloadSize = config.getConfigValue("server.max-payload-size");
    ConfigValue parallelism = config.getConfigValue("snail.parallelism");

    assertThat(maxPayloadSize.getValue()).isEqualTo("1048576");
    assertThat(maxPayloadSize.getSourceOrdinal()).isEqualTo(50);
    assertThat(parallelism.getValue()).isEqualTo("0");
    assertThat(parallelism.getSourceOrdinal()).isEqualTo(100);
  }
}
