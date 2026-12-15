package com.nextloop.ospital.comms.internal.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nextloop.ospital.platform.security.Role;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Request shapes of the comment routes (messages as the PoC). */
final class CommentRequests {
  static final String TYPE_VALUES = "NOTE, QUERY, TPA_REPLY, SYSTEM, HOSPITAL_NOTE";
  static final String TYPE_MESSAGE = "type must be one of the following values: " + TYPE_VALUES;

  private CommentRequests() {}

  /** POST /comments. SYSTEM comments are written by the system only. */
  record Create(
      @NotNull(message = "text must be a string") String text,
      @NotNull(message = TYPE_MESSAGE)
          @Pattern(regexp = "NOTE|QUERY|TPA_REPLY|SYSTEM|HOSPITAL_NOTE", message = TYPE_MESSAGE)
          @Pattern(
              regexp = "NOTE|QUERY|TPA_REPLY|HOSPITAL_NOTE",
              message = "SYSTEM comments cannot be created manually")
          String type,
      String insuranceRequestId,
      String hospitalId,
      String fileUrl) {

    @JsonIgnore
    @AssertTrue(message = "insuranceRequestId must be provided unless type is HOSPITAL_NOTE")
    public boolean isClaimGivenUnlessManagerNote() {
      return "HOSPITAL_NOTE".equals(type) || insuranceRequestId != null;
    }

    @JsonIgnore
    @AssertTrue(message = "hospitalId must be provided if type is HOSPITAL_NOTE")
    public boolean isHospitalGivenForManagerNote() {
      return !"HOSPITAL_NOTE".equals(type) || hospitalId != null;
    }
  }

  /**
   * GET /comments. {@code skip}, {@code sortBy}, {@code sortOrder} and {@code role} are accepted
   * and ignored.
   */
  record ListQuery(
      @Min(value = 0, message = "skip must not be less than 0") Integer skip,
      @Min(value = -50, message = "take must not be less than -50")
          @Max(value = 50, message = "take must not be greater than 50")
          Integer take,
      String sortBy,
      @Pattern(
              regexp = "asc|desc",
              message = "sortOrder must be one of the following values: asc, desc")
          String sortOrder,
      String cursor,
      com.nextloop.ospital.comms.internal.persistence.CommentType type,
      String insuranceRequestId,
      String hospitalId,
      String createdBy,
      Role role) {}

  record MarkClaimRead(String insuranceRequestId) {}
}
