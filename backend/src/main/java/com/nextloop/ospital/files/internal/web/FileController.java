package com.nextloop.ospital.files.internal.web;

import com.nextloop.ospital.files.internal.service.FileService;
import com.nextloop.ospital.files.internal.service.FileService.IncomingFile;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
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

  private static IncomingFile incoming(MultipartFile file) {
    try {
      String name = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
      return new IncomingFile(name, file.getContentType(), file.getBytes());
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
