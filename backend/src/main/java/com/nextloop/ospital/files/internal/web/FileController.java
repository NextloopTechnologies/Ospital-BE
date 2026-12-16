package com.nextloop.ospital.files.internal.web;

import com.nextloop.ospital.files.internal.service.FileService;
import com.nextloop.ospital.files.internal.service.FileService.IncomingFile;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.ValidationException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/v1/file")
class FileController {
  private final FileService service;

  FileController(FileService service) {
    this.service = service;
  }

  /** Multipart: {@code file} and {@code folder} (profiles, claims or hospitals). */
  @PostMapping("/upload")
  @PreAuthorize("hasAuthority('FILE_SINGLE_UPLOAD')")
  @ResponseStatus(HttpStatus.CREATED)
  UploadedFileResponse upload(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestParam(name = "file", required = false) MultipartFile file,
      @RequestParam(name = "folder", required = false) String folder) {
    if (file == null || file.isEmpty() && file.getOriginalFilename() == null) {
      throw ApiException.badRequest("File ['file'] is required!");
    }
    return UploadedFileResponse.from(service.upload(caller, folder, incoming(file)));
  }

  /** Multipart: up to 6 {@code files} and {@code folder}. Answers 201 like the PoC. */
  @PostMapping("/bulkUpload")
  @PreAuthorize("hasAuthority('FILE_BULK_UPLOAD')")
  @ResponseStatus(HttpStatus.CREATED)
  List<UploadedFileResponse> bulkUpload(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestParam(name = "files", required = false) List<MultipartFile> files,
      @RequestParam(name = "folder", required = false) String folder) {
    int count = files == null ? 0 : files.size();
    if (count > FileService.MAX_BULK_FILES) {
      throw ApiException.badRequest("Too many files");
    }
    if (count == 0) {
      throw ApiException.badRequest(
          "Upload atleast 1 or max " + FileService.MAX_BULK_FILES + " files!");
    }
    return service
        .uploadAll(caller, folder, files.stream().map(FileController::incoming).toList())
        .stream()
        .map(UploadedFileResponse::from)
        .toList();
  }

  /**
   * A short-lived link that saves a claim document under its original name. The caller must be able
   * to see the claim; anything else is a 404.
   */
  @GetMapping("/download-url")
  @PreAuthorize("hasAuthority('CLAIM_READ')")
  Map<String, String> downloadUrl(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestParam(name = "key", required = false) String key) {
    if (key == null) {
      throw new ValidationException(
          List.of(
              "key must be shorter than or equal to 512 characters",
              "key should not be empty",
              "key must be a string"));
    }
    if (key.isEmpty()) {
      throw new ValidationException(List.of("key should not be empty"));
    }
    if (key.length() > 512) {
      throw new ValidationException(List.of("key must be shorter than or equal to 512 characters"));
    }
    var link = service.downloadLink(caller, key);
    return Map.of("url", String.valueOf(link.url()), "fileName", link.fileName());
  }

  /** Deletes stored files and their document records. Answers {@code {"deletedFiles": [keys]}}. */
  @DeleteMapping("/bulkDelete")
  @PreAuthorize("hasAuthority('FILE_SINGLE_UPLOAD')")
  Map<String, List<String>> bulkDelete(
      @AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody DeleteFilesRequest r) {
    return Map.of("deletedFiles", service.delete(caller, r.fileNames()));
  }

  private static IncomingFile incoming(MultipartFile file) {
    try {
      String name = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
      return new IncomingFile(name, file.getContentType(), file.getBytes());
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
