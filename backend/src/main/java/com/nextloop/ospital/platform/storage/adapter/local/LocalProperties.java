package com.nextloop.ospital.platform.storage.adapter.local;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code HMS_STORAGE_LOCAL_DIR}: folder for provider {@code local} (default ./local-storage). */
@ConfigurationProperties("hms.storage.local")
public record LocalProperties(String directory) {
  public LocalProperties {
    directory = directory == null || directory.isBlank() ? "./local-storage" : directory;
  }
}
