package com.nextloop.ospital.platform.storage;

import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code HMS_STORAGE_PROVIDER}: the name of the storage provider; none when not set. */
@ConfigurationProperties("hms.storage")
public record StorageProperties(String provider) {
  public StorageProperties {
    provider =
        provider == null || provider.isBlank() ? "none" : provider.trim().toLowerCase(Locale.ROOT);
  }
}
