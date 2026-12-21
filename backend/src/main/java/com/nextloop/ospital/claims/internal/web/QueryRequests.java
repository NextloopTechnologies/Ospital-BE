package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Bodies of the query routes. */
final class QueryRequests {
  private QueryRequests() {}

  /** POST /queries: {@code enhancementId} makes it a query of that enhancement. */
  record Create(
      @NotNull(message = "insuranceRequestId must be a string") String insuranceRequestId,
      String enhancementId,
      String notes,
      String resolvedRemarks,
      Boolean isResolved,
      @NotNull(message = "documents must be an array") List<@Valid DocumentRequest> documents) {}

  /**
   * PATCH /queries/{id}: all optional; {@code insuranceRequestId} and {@code enhancementId} are
   * ignored.
   */
  record Update(
      String insuranceRequestId,
      String enhancementId,
      String notes,
      String resolvedRemarks,
      Boolean isResolved,
      List<@Valid DocumentRequest> documents) {}
}
