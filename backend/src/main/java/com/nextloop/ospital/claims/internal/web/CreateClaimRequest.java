package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;

/**
 * Body of POST /claims. {@code assignedTo} is accepted and ignored (as in the PoC). Dates and money
 * are checked in the service, which names the field in its message.
 */
public record CreateClaimRequest(
    @NotNull(message = "patientId must be a string") String patientId,
    String description,
    Boolean isPreAuth,
    @NotNull(message = "doctorName must be a string") String doctorName,
    @NotNull(message = "tpaName must be a string") String tpaName,
    @NotNull(message = "insuranceCompany must be a string") String insuranceCompany,
    String assignedTo,
    @Pattern(regexp = ClaimMessages.STATUS_REGEX, message = ClaimMessages.STATUS_MESSAGE)
        String status,
    String additionalNotes,
    String dischargeSummary,
    String settlementSummary,
    String settlementAmount,
    String actualQuotedAmount,
    String totalBill,
    String totalApproval,
    String transactionId,
    String tds,
    String deduction,
    String settlementDate,
    String updatedSettlementDate,
    String dateOfAdmission,
    String dateOfDischarge,
    String diagnosis,
    String provisionalAmount,
    Boolean isBasicClaimUpdate,
    @NotNull(message = "documents must be an array") List<@Valid DocumentRequest> documents) {}
