package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;

/** Bodies of the enhancement routes (messages as the PoC). */
final class EnhancementRequests {
  static final String ALLOWED_MESSAGE = "SENT_TO_TPA,QUERIED,APPROVED,DENIED are allowed!";
  static final String ALLOWED_REGEX = "SENT_TO_TPA|QUERIED|APPROVED|DENIED";

  private EnhancementRequests() {}

  /**
   * POST /enhancements: {@code insuranceRequestId} is the claim's id. A status is refused in code.
   */
  record Create(
      @NotNull(message = "insuranceRequestId must be a string") String insuranceRequestId,
      @NotNull(message = "numberOfDays must be an integer number") Integer numberOfDays,
      String doctorName,
      String notes,
      @Pattern(regexp = ClaimMessages.STATUS_REGEX, message = ClaimMessages.STATUS_MESSAGE)
          @Pattern(regexp = ALLOWED_REGEX, message = ALLOWED_MESSAGE)
          String status,
      String dischargeSummary,
      String settlementSummary,
      @NotNull(message = "documents must be an array") List<@Valid DocumentRequest> documents) {}

  /**
   * PATCH /enhancements/{id}: the same fields, all optional ({@code insuranceRequestId} is
   * ignored).
   */
  record Update(
      String insuranceRequestId,
      Integer numberOfDays,
      String doctorName,
      String notes,
      @Pattern(regexp = ClaimMessages.STATUS_REGEX, message = ClaimMessages.STATUS_MESSAGE)
          @Pattern(regexp = ALLOWED_REGEX, message = ALLOWED_MESSAGE)
          String status,
      String dischargeSummary,
      String settlementSummary,
      List<@Valid DocumentRequest> documents) {}
}
