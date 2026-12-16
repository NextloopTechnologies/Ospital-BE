package com.nextloop.ospital;

import com.nextloop.ospital.platform.storage.FileStorage;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory storage for tests: remembers what was put and makes fake links. */
public class FakeFileStorage implements FileStorage {
  public record Stored(byte[] content, String contentType, Map<String, String> metadata) {}

  public final Map<String, Stored> files = new ConcurrentHashMap<>();

  @Override
  public void put(String key, byte[] content, String contentType, Map<String, String> metadata) {
    files.put(key, new Stored(content, contentType, Map.copyOf(metadata)));
  }

  @Override
  public Optional<Map<String, String>> metadata(String key) {
    return Optional.ofNullable(files.get(key)).map(Stored::metadata);
  }

  @Override
  public void delete(Collection<String> keys) {
    keys.forEach(files::remove);
  }

  @Override
  public String downloadUrl(String key, Duration validFor, String downloadName) {
    return "http://files.test/" + key + (downloadName == null ? "" : "?name=" + downloadName);
  }

  @Override
  public String publicUrl(String key) {
    return "http://files.test/" + key;
  }
}
