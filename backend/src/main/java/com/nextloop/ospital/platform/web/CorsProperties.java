package com.nextloop.ospital.platform.web;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Browser origins that may call the API: {@code HMS_CORS_ALLOWED_ORIGINS} (or the PoC's {@code
 * ALLOWED_ORIGINS}), comma separated, for example {@code
 * https://app.example.com,http://localhost:3000}.
 */
@ConfigurationProperties("hms.cors")
public record CorsProperties(String allowedOrigins) {
  /** The origins as a list: trimmed, empty entries dropped, no trailing slash. */
  public List<String> origins() {
    if (allowedOrigins == null || allowedOrigins.isBlank()) {
      return List.of();
    }
    return Arrays.stream(allowedOrigins.split(","))
        .map(String::trim)
        .map(o -> o.endsWith("/") ? o.substring(0, o.length() - 1) : o)
        .filter(o -> !o.isEmpty())
        .toList();
  }
}
