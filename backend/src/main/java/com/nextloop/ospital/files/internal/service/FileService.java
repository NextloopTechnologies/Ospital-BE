package com.nextloop.ospital.files.internal.service;

import com.nextloop.ospital.files.ClaimDocumentAccess;
import com.nextloop.ospital.files.FileOwners;
import com.nextloop.ospital.files.FileRecords;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.storage.FileStorage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Upload rules of the PoC: folders, allowed types, size, key naming, WebP and PDF compression. */
@Service
public class FileService {
  /** A file as received; the web layer converts the multipart type. */
  public record IncomingFile(String originalName, String contentType, byte[] content) {}

  /** Where a file was stored; {@code url} is only set for profile pictures (public). */
  public record StoredFile(String key, String url) {}

  public static final Set<String> FOLDERS = Set.of("profiles", "claims", "hospitals");
  public static final int MAX_BULK_FILES = 6;
  static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
  static final List<String> ALLOWED_TYPES =
      List.of(
          "image/jpeg",
          "image/png",
          "image/webp",
          "image/jpg",
          "application/pdf",
          "application/vnd.ms-excel",
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  /** Metadata key that records which hospital uploaded the object; checked on delete. */
  public static final String OWNER_SCOPE = "owner-scope";

  public static final String ADMIN_OWNER_SCOPE = "admin";

  /** A download link and the name the file should be saved under. */
  public record DownloadLink(String url, String fileName) {}

  /** Short on purpose: the link is fetched right when the user presses Download. */
  private static final Duration DOWNLOAD_LINK_LIFETIME = Duration.ofSeconds(300);

  private final FileStorage storage;
  private final ImageCompressor images;
  private final PdfCompressor pdfs;
  private final ClaimDocumentAccess claimDocuments;
  private final List<FileOwners> owners;
  private final List<FileRecords> records;

  FileService(
      FileStorage storage,
      ImageCompressor images,
      PdfCompressor pdfs,
      ClaimDocumentAccess claimDocuments,
      List<FileOwners> owners,
      List<FileRecords> records) {
    this.storage = storage;
    this.images = images;
    this.pdfs = pdfs;
    this.claimDocuments = claimDocuments;
    this.owners = owners;
    this.records = records;
  }

  /**
   * Link for a claim document the caller can already see; anything else is a 404, so the existence
   * of other files is not revealed.
   */
  public DownloadLink downloadLink(AuthenticatedUser caller, String key) {
    if (!claimDocuments.canDownload(key, scopeOf(caller))) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Document not found");
    }
    String name = FileNames.downloadName(key);
    String url = storage.downloadUrl(key, DOWNLOAD_LINK_LIFETIME, name);
    if (url == null) {
      throw ApiException.unavailable("File storage is not configured");
    }
    return new DownloadLink(url, name);
  }

  /**
   * Admins may delete any file. Hospital users only files their hospital uploaded or that one of
   * their own records points at (403 otherwise). Deleted files lose their document records too.
   */
  public List<String> delete(AuthenticatedUser caller, List<String> keys) {
    Optional<UUID> scope = scopeOf(caller);
    if (scope.isPresent()) {
      for (String key : keys) {
        boolean uploadedByTheirHospital =
            storage
                .metadata(key)
                .map(m -> scope.get().toString().equals(m.get(OWNER_SCOPE)))
                .orElse(false);
        boolean referenced =
            owners.stream().anyMatch(o -> o.isReferencedBy(key, scope.get(), caller.id()));
        if (!uploadedByTheirHospital && !referenced) {
          throw ApiException.forbidden("Not allowed to delete file: " + key);
        }
      }
    }
    storage.delete(keys);
    records.forEach(r -> r.forget(keys));
    return keys;
  }

  private static Optional<UUID> scopeOf(AuthenticatedUser caller) {
    if (caller.isManagerWithoutHospital()) {
      throw ApiException.forbidden("No hospital assigned to this user");
    }
    return caller.hospitalScope();
  }

  public StoredFile upload(AuthenticatedUser caller, String folder, IncomingFile file) {
    return uploadAll(caller, folder, List.of(file)).get(0);
  }

  /** All files are checked first; nothing is stored unless every file is acceptable. */
  public List<StoredFile> uploadAll(
      AuthenticatedUser caller, String folder, List<IncomingFile> files) {
    if (!FOLDERS.contains(folder)) {
      throw ApiException.badRequest(
          "Invalid folder. Only \"profiles\", \"claims\" or \"hospitals\" allowed.");
    }
    String ownerScope = ownerScope(caller);
    files.forEach(FileService::check);
    List<StoredFile> stored = new ArrayList<>();
    for (IncomingFile file : files) {
      stored.add(store(folder, ownerScope, file));
    }
    return stored;
  }

  private static void check(IncomingFile file) {
    if (!ALLOWED_TYPES.contains(file.contentType())) {
      throw ApiException.badRequest(
          "Invalid file type. Only the following types are allowed: "
              + String.join(",", ALLOWED_TYPES));
    }
    if (file.content().length > MAX_FILE_BYTES) {
      throw ApiException.badRequest(
          "File too large, Max: " + (MAX_FILE_BYTES / 1024 / 1024) + " MB");
    }
  }

  private StoredFile store(String folder, String ownerScope, IncomingFile file) {
    String ext = extension(file.originalName());
    String safeName = safeName(file.originalName(), ext);
    boolean image = file.contentType().startsWith("image/");
    String storedExt = image ? ImageCompressor.EXTENSION : ext;
    String contentType = image ? ImageCompressor.MIME : file.contentType();
    String key = folder + "/" + safeName + "_" + UUID.randomUUID() + storedExt;

    byte[] content = file.content();
    if ("application/pdf".equals(file.contentType())) {
      content = pdfs.compress(content);
    } else if (image) {
      content = images.toWebp(content);
    }
    storage.put(key, content, contentType, Map.of(OWNER_SCOPE, ownerScope));
    return new StoredFile(key, folder.equals("profiles") ? storage.publicUrl(key) : null);
  }

  /**
   * Hospital whose people uploaded the file, or "admin". A hospital user without one may not
   * upload.
   */
  private static String ownerScope(AuthenticatedUser caller) {
    if (caller.isManagerWithoutHospital()) {
      throw ApiException.forbidden("No hospital assigned to this user");
    }
    return caller.hospitalScope().map(UUID::toString).orElse(ADMIN_OWNER_SCOPE);
  }

  /** Same as Node's path.extname: from the last dot of the file name, empty for ".hidden" files. */
  static String extension(String name) {
    String base = name.substring(name.lastIndexOf('/') + 1);
    int dot = base.lastIndexOf('.');
    return dot <= 0 ? "" : base.substring(dot);
  }

  /** Name without extension, letters, digits, underscore and dash only, at most 50 characters. */
  static String safeName(String originalName, String ext) {
    String base =
        ext.isEmpty()
            ? originalName
            : originalName.replaceFirst(java.util.regex.Pattern.quote(ext), "");
    String cleaned = base.replaceAll("[^a-zA-Z0-9_-]", "_");
    return cleaned.length() > 50 ? cleaned.substring(0, 50) : cleaned;
  }
}
