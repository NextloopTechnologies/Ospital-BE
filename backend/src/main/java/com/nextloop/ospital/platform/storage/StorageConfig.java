package com.nextloop.ospital.platform.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class StorageConfig {
  /** Used until an S3 adapter exists: no storage, so no links. Tests replace it with @Primary. */
  @Bean
  FileUrlProvider noFileUrls() {
    return key -> null;
  }
}
