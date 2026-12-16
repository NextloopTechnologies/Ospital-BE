package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.internal.persistence.Claim;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.persistence.ClaimQuery;
import com.nextloop.ospital.claims.internal.persistence.Enhancement;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the JSON field maps of the PoC's Prisma rows (field names and order of the model; money as
 * text). Maps keep the exact shape without one class per variant.
 */
final class ClaimMapper {
  private ClaimMapper() {}

  static Map<String, Object> scalars(Claim c) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", c.getId());
    m.put("refNumber", c.getRefNumber());
    m.put("patientId", c.getPatientId());
    m.put("description", c.getDescription());
    m.put("doctorName", c.getDoctorName());
    m.put("isPreAuth", c.isPreAuth());
    m.put("insuranceCompany", c.getInsuranceCompany());
    m.put("tpaName", c.getTpaName());
    m.put("assignedTo", c.getAssignedTo());
    m.put("status", c.getStatus());
    m.put("additionalNotes", c.getAdditionalNotes());
    m.put("dischargeSummary", c.getDischargeSummary());
    m.put("settlementSummary", c.getSettlementSummary());
    m.put("settlementAmount", Money.format(c.getSettlementAmount()));
    m.put("actualQuotedAmount", Money.format(c.getActualQuotedAmount()));
    m.put("createdAt", c.getCreatedAt());
    m.put("updatedAt", c.getUpdatedAt());
    m.put("totalBill", Money.format(c.getTotalBill()));
    m.put("totalApproval", Money.format(c.getTotalApproval()));
    m.put("transactionId", c.getTransactionId());
    m.put("tds", Money.format(c.getTds()));
    m.put("deduction", Money.format(c.getDeduction()));
    m.put("settlementDate", c.getSettlementDate());
    m.put("updatedSettlementDate", c.getUpdatedSettlementDate());
    m.put("dateOfAdmission", c.getDateOfAdmission());
    m.put("dateOfDischarge", c.getDateOfDischarge());
    m.put("diagnosis", c.getDiagnosis());
    m.put("provisionalAmount", Money.format(c.getProvisionalAmount()));
    return m;
  }

  /** A document row; {@code url} is the download link when there is one, else the stored value. */
  static Map<String, Object> document(ClaimDocument d, String link) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", d.getId());
    m.put("url", link != null ? link : d.getUrl());
    m.put("fileName", d.getFileName());
    m.put("type", d.getType());
    m.put("remark", d.getRemark());
    m.put("uploadedBy", d.getUploadedBy());
    m.put("insuranceRequestId", d.getClaimId());
    m.put("enhancementId", d.getEnhancementId());
    m.put("queryId", d.getQueryId());
    m.put("uploadedAt", d.getUploadedAt());
    return m;
  }

  static Map<String, Object> query(ClaimQuery q) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", q.getId());
    m.put("insuranceRequestId", q.getClaimId());
    m.put("enhancementId", q.getEnhancementId());
    m.put("notes", q.getNotes());
    m.put("resolvedRemarks", q.getResolvedRemarks());
    m.put("isResolved", q.isResolved());
    m.put("raisedAt", q.getRaisedAt());
    return m;
  }

  static Map<String, Object> enhancement(Enhancement e) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", e.getId());
    m.put("insuranceRequestId", e.getClaimId());
    m.put("numberOfDays", e.getNumberOfDays());
    m.put("doctorName", e.getDoctorName());
    m.put("raisedAt", e.getRaisedAt());
    m.put("respondedAt", e.getRespondedAt());
    m.put("notes", e.getNotes());
    m.put("dischargeSummary", e.getDischargeSummary());
    m.put("settlementSummary", e.getSettlementSummary());
    m.put("status", e.getStatus());
    return m;
  }
}
