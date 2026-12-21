package com.nextloop.ospital.files.internal.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Shrinks PDFs with Ghostscript ({@code gs}) like the PoC: at most 2 at a time, 60 seconds each. If
 * Ghostscript is missing or fails the original PDF is stored (logged, not an error).
 */
@Component
class PdfCompressor {
  private static final Logger log = LoggerFactory.getLogger(PdfCompressor.class);
  private static final long TIMEOUT_SECONDS = 60;

  private final Semaphore slots = new Semaphore(2);

  byte[] compress(byte[] original) {
    Path in = null;
    Path out = null;
    try {
      slots.acquire();
      in = Files.createTempFile("ospital-", ".pdf");
      out = Files.createTempFile("ospital-", "-compressed.pdf");
      Files.write(in, original);
      Process process =
          new ProcessBuilder(
                  List.of(
                      "gs",
                      "-dSAFER",
                      "-sDEVICE=pdfwrite",
                      "-dCompatibilityLevel=1.4",
                      "-dPDFSETTINGS=/screen",
                      "-dNOPAUSE",
                      "-dBATCH",
                      "-dQUIET",
                      "-sOutputFile=" + out,
                      in.toString()))
              .redirectErrorStream(true)
              .start();
      if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        log.warn("PDF compression timed out; storing the original");
        return original;
      }
      if (process.exitValue() != 0) {
        log.warn("PDF compression failed (exit {}); storing the original", process.exitValue());
        return original;
      }
      byte[] compressed = Files.readAllBytes(out);
      return compressed.length == 0 ? original : compressed;
    } catch (IOException e) {
      log.warn("PDF compression unavailable ({}); storing the original", e.getMessage());
      return original;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return original;
    } finally {
      slots.release();
      deleteQuietly(in);
      deleteQuietly(out);
    }
  }

  private static void deleteQuietly(Path file) {
    if (file != null) {
      try {
        Files.deleteIfExists(file);
      } catch (IOException ignored) {
        // temp file: the OS cleans it up
      }
    }
  }
}
