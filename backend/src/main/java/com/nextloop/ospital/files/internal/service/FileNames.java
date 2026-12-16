package com.nextloop.ospital.files.internal.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** The name a user sees when saving a stored file (the PoC's file-name rules). */
final class FileNames {
  private static final Pattern UUID_SUFFIX =
      Pattern.compile(
          "_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?=\\.[^.]+$|$)",
          Pattern.CASE_INSENSITIVE);

  private FileNames() {}

  /**
   * Folder and upload id removed, extension kept: {@code claims/report_<uuid>.pdf} gives
   * report.pdf.
   */
  static String downloadName(String key) {
    String base = key.substring(key.lastIndexOf('/') + 1);
    if (base.isEmpty()) {
      base = "document";
    }
    String name = UUID_SUFFIX.matcher(base).replaceFirst("");
    // only the extension is left (for example "_<uuid>.png"): avoid a hidden ".png" file
    return name.isEmpty() || name.startsWith(".") ? "document" + name : name;
  }

  static String urlEncode(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
  }
}
