package com.nextloop.ospital.platform.storage;

/**
 * One way of storing files (a plug-in). Declare it as a bean and its {@link #id()} becomes a valid
 * value of {@code HMS_STORAGE_PROVIDER}. Nothing else changes: the provider owns its settings (for
 * example {@code hms.storage.s3.*}) and {@link #create()} runs only when it is selected, so an
 * unused provider needs no configuration.
 */
public interface StorageProvider {
  /** Lower-case name used in the configuration, for example {@code s3}. */
  String id();

  /**
   * Builds the storage; throws IllegalStateException with a clear message if settings are missing.
   */
  FileStorage create();
}
