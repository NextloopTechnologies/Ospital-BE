package com.nextloop.ospital.claims.internal.service;

import java.util.List;

/** Fields a client may send when creating or editing a claim; null means "not sent". */
public record ClaimData(
    String patientId,
    String description,
    Boolean isPreAuth,
    String doctorName,
    String tpaName,
    String insuranceCompany,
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
    List<DocumentInput> documents) {

  /** A document in a claim request; {@code id} is set when an existing document is edited. */
  public record DocumentInput(String id, String fileName, String type, String remark) {}
}
