package com.nextloop.ospital.platform.error;

/** Replaces the PoC's Prisma P2025 mapping: 404 with message "Record not found" and the path. */
public class RecordNotFoundException extends RuntimeException {
  public RecordNotFoundException() {
    super("Record not found");
  }
}
