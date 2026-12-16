package com.nextloop.ospital.platform.storage.adapter.local;

import com.nextloop.ospital.platform.storage.FileStorage;
import com.nextloop.ospital.platform.storage.StorageProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import org.springframework.stereotype.Component;

/**
 * Provider {@code local}: files in a folder on this machine, for development. No download links.
 */
@Component
class LocalStorageProvider implements StorageProvider {
  private final LocalProperties props;

  LocalStorageProvider(LocalProperties props) {
    this.props = props;
  }

  @Override
  public String id() {
    return "local";
  }

  @Override
  public FileStorage create() {
    Path root = Path.of(props.directory()).toAbsolutePath().normalize();
    return new FileStorage() {
      @Override
      public void put(
          String key, byte[] content, String contentType, Map<String, String> metadata) {
        Path file = resolve(key);
        try {
          Files.createDirectories(file.getParent());
          Files.write(file, content);
          Properties meta = new Properties();
          meta.putAll(metadata);
          meta.setProperty("content-type", contentType);
          try (var out = Files.newOutputStream(sidecar(file))) {
            meta.store(out, null);
          }
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
      }

      @Override
      public Optional<Map<String, String>> metadata(String key) {
        Path file = resolve(key);
        if (!Files.exists(file)) {
          return Optional.empty();
        }
        Properties meta = new Properties();
        try (var in = Files.newInputStream(sidecar(file))) {
          meta.load(in);
        } catch (IOException e) {
          return Optional.of(Map.of());
        }
        Map<String, String> result = new java.util.HashMap<>();
        meta.forEach((k, v) -> result.put(k.toString(), v.toString()));
        return Optional.of(result);
      }

      @Override
      public void delete(Collection<String> keys) {
        for (String key : keys) {
          try {
            Path file = resolve(key);
            Files.deleteIfExists(file);
            Files.deleteIfExists(sidecar(file));
          } catch (IOException e) {
            throw new UncheckedIOException(e);
          }
        }
      }

      @Override
      public String downloadUrl(String key, Duration validFor, String downloadName) {
        return null;
      }

      @Override
      public String publicUrl(String key) {
        return null;
      }

      /** A key can never leave the storage folder. */
      private Path resolve(String key) {
        Path file = root.resolve(key).normalize();
        if (!file.startsWith(root)) {
          throw new IllegalArgumentException("Invalid file key");
        }
        return file;
      }

      private Path sidecar(Path file) {
        return file.resolveSibling(file.getFileName() + ".meta");
      }
    };
  }
}
