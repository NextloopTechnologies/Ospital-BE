package com.nextloop.ospital.platform.storage;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class StorageConfig {
  /**
   * Picks the configured provider by name; an unknown name stops start-up and lists the valid ones.
   */
  @Bean
  FileStorage fileStorage(StorageProperties properties, List<StorageProvider> providers) {
    return providers.stream()
        .filter(p -> p.id().equals(properties.provider()))
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalStateException(
                    "Unknown storage provider '"
                        + properties.provider()
                        + "' (HMS_STORAGE_PROVIDER). Available: "
                        + providers.stream()
                            .map(StorageProvider::id)
                            .sorted()
                            .collect(Collectors.joining(", "))))
        .create();
  }
}
