package com.nextloop.ospital.files.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nextloop.ospital.files.internal.service.FileService.StoredFile;

/** {@code {"key": ...}} and, for profile pictures only, the public {@code url}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
record UploadedFileResponse(String key, String url) {
  static UploadedFileResponse from(StoredFile f) {
    return new UploadedFileResponse(f.key(), f.url());
  }
}
