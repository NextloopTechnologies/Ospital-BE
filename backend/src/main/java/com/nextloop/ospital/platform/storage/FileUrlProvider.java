package com.nextloop.ospital.platform.storage;

/** Port: a time-limited download link for a stored file. The S3 adapter arrives with uploads. */
public interface FileUrlProvider {
  /** Link valid for a few hours, or null when no storage is configured. */
  String downloadUrl(String key);
}
