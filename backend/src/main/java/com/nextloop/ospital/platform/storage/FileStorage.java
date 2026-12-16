package com.nextloop.ospital.platform.storage;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Port: where uploaded files live. Providers (none, local, s3 ...) are chosen by name with {@code
 * hms.storage.provider}; see {@link StorageProvider}. Keys look like {@code claims/name_uuid.pdf}.
 */
public interface FileStorage {
  /** How long a download link lasts unless the caller says otherwise (as the PoC: 3 hours). */
  Duration DEFAULT_LINK_LIFETIME = Duration.ofHours(3);

  /** Stores the bytes under the key, with free-form metadata kept next to the file. */
  void put(String key, byte[] content, String contentType, Map<String, String> metadata);

  /** The metadata of a stored file, empty when the file does not exist. */
  Optional<Map<String, String>> metadata(String key);

  void delete(Collection<String> keys);

  /**
   * A time-limited download link, or null when this provider cannot make links. A download name
   * makes the browser save the file under that name instead of showing it.
   */
  String downloadUrl(String key, Duration validFor, String downloadName);

  /** Link valid for {@link #DEFAULT_LINK_LIFETIME}; null when there are no links. */
  default String downloadUrl(String key) {
    return downloadUrl(key, DEFAULT_LINK_LIFETIME, null);
  }

  /** Permanent public address of a file (profile pictures), or null when there is none. */
  String publicUrl(String key);
}
