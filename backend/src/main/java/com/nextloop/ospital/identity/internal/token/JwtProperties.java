package com.nextloop.ospital.identity.internal.token;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code HMS_SECURITY_JWT_SECRET} (at least 32 characters) and {@code HMS_SECURITY_JWT_TTL}. */
@ConfigurationProperties("hms.security.jwt")
public record JwtProperties(String secret, Duration ttl) {
  public JwtProperties {
    ttl = ttl == null ? Duration.ofDays(1) : ttl;
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalStateException(
          "HMS_SECURITY_JWT_SECRET (hms.security.jwt.secret) must be set to at least 32 characters");
    }
  }
}
