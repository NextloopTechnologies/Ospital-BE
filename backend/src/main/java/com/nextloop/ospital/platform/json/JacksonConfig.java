package com.nextloop.ospital.platform.json;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

/** Jackson 3 settings that keep the PoC wire format (docs/adr/ADR-014, section 5). */
@Configuration
class JacksonConfig {
  /** JavaScript's {@code toISOString()}: always UTC, always three fraction digits, ends in Z. */
  private static final DateTimeFormatter ISO_MILLIS =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  @Bean
  SimpleModule apiFormatModule() {
    SimpleModule module = new SimpleModule("ospital-api-format");
    module.addSerializer(
        Instant.class,
        new StdSerializer<>(Instant.class) {
          @Override
          public void serialize(Instant value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString(ISO_MILLIS.format(value));
          }
        });
    return module;
  }
}
