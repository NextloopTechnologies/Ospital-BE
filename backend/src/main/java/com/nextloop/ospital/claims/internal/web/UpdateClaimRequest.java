package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;

/** Body of PATCH /claims/{refNumber}: the create fields, all optional, plus the basic-edit flag. */
public record UpdateClaimRequest(
    String patientId,
    String description,
    Boolean isPreAuth,
    String doctorName,
    String tpaName,
    String insuranceCompany,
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
    List<@Valid DocumentRequest> documents) {}
