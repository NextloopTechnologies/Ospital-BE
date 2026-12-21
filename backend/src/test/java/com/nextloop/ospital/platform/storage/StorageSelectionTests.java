package com.nextloop.ospital.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The provider is chosen by name; an unknown name stops start-up and lists the valid ones. */
class StorageSelectionTests {
  static class Marker implements FileStorage {
    final String name;

    Marker(String name) {
      this.name = name;
    }

    public void put(String key, byte[] content, String contentType, Map<String, String> metadata) {}

    public Optional<Map<String, String>> metadata(String key) {
      return Optional.empty();
    }

    public void delete(Collection<String> keys) {}

    public String downloadUrl(String key, Duration validFor, String downloadName) {
      return null;
    }

    public String publicUrl(String key) {
      return null;
    }
  }

  @Configuration
  @EnableConfigurationProperties(StorageProperties.class)
  static class Providers {
    @Bean
    StorageProvider none() {
      return provider("none");
    }

    @Bean
    StorageProvider s3() {
      return provider("s3");
    }

    @Bean
    StorageProvider imagekit() {
      return provider("imagekit");
    }

    static StorageProvider provider(String id) {
      return new StorageProvider() {
        public String id() {
          return id;
        }

        public FileStorage create() {
          return new Marker(id);
        }
      };
    }
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(StorageConfig.class, Providers.class);

  @Test
  void noSettingMeansNone() {
    runner.run(ctx -> assertThat(((Marker) ctx.getBean(FileStorage.class)).name).isEqualTo("none"));
  }

  @Test
  void theNamedProviderIsUsedCaseInsensitively() {
    runner
        .withPropertyValues("hms.storage.provider= IMAGEKIT ")
        .run(
            ctx ->
                assertThat(((Marker) ctx.getBean(FileStorage.class)).name).isEqualTo("imagekit"));
  }

  @Test
  void anUnknownNameFailsAndListsTheValidOnes() {
    runner
        .withPropertyValues("hms.storage.provider=aws")
        .run(
            ctx ->
                assertThat(ctx.getStartupFailure())
                    .rootCause()
                    .hasMessageContaining("Unknown storage provider 'aws'")
                    .hasMessageContaining("Available: imagekit, none, s3"));
  }
}
