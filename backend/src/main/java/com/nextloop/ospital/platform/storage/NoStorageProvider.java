package com.nextloop.ospital.platform.storage;

import com.nextloop.ospital.platform.error.ApiException;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Provider {@code none}: no storage. Uploads answer 503; there are no links; deletes do nothing.
 */
@Component
class NoStorageProvider implements StorageProvider {
  @Override
  public String id() {
    return "none";
  }

  @Override
  public FileStorage create() {
    return new FileStorage() {
      @Override
      public void put(
          String key, byte[] content, String contentType, Map<String, String> metadata) {
        throw ApiException.unavailable("File storage is not configured");
      }

      @Override
      public Optional<Map<String, String>> metadata(String key) {
        return Optional.empty();
      }

      @Override
      public void delete(Collection<String> keys) {}

      @Override
      public String downloadUrl(String key, Duration validFor, String downloadName) {
        return null;
      }

      @Override
      public String publicUrl(String key) {
        return null;
      }
    };
  }
}
