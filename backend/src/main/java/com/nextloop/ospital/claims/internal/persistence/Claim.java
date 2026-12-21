package com.nextloop.ospital.claims.internal.persistence;

import com.nextloop.ospital.platform.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** An insurance claim (PoC: InsuranceRequest). The patient and the assignee are plain ids. */
@Entity
@Table(schema = "claims", name = "claim")
public class Claim extends AuditedEntity {
  @Column(name = "ref_number", nullable = false)
  private String refNumber;

  @Column(name = "patient_id", nullable = false)
  private UUID patientId;

  /** The patient's hospital, copied when the claim is created or its patient changes. */
  @Column(name = "hospital_id")
  private UUID hospitalId;

  private String description;

  @Column(name = "doctor_name", nullable = false)
  private String doctorName;

  @Column(name = "is_pre_auth", nullable = false)
  private boolean preAuth;

  @Column(name = "insurance_company", nullable = false)
  private String insuranceCompany;

  @Column(name = "tpa_name", nullable = false)
  private String tpaName;

  @Column(name = "assigned_to")
  private UUID assignedTo;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ClaimStatus status = ClaimStatus.PENDING;

  @Column(name = "additional_notes")
  private String additionalNotes;

  @Column(name = "discharge_summary")
  private String dischargeSummary;

  @Column(name = "settlement_summary")
  private String settlementSummary;

  @Column(name = "settlement_amount")
  private BigDecimal settlementAmount;

  @Column(name = "actual_quoted_amount")
  private BigDecimal actualQuotedAmount;

  @Column(name = "total_bill")
  private BigDecimal totalBill;

  @Column(name = "total_approval")
  private BigDecimal totalApproval;

  @Column(name = "transaction_id")
  private String transactionId;

  private BigDecimal tds;
  private BigDecimal deduction;

  @Column(name = "settlement_date")
  private Instant settlementDate;

  @Column(name = "updated_settlement_date")
  private Instant updatedSettlementDate;

  @Column(name = "date_of_admission")
  private Instant dateOfAdmission;

  @Column(name = "date_of_discharge")
  private Instant dateOfDischarge;

  private String diagnosis;

  @Column(name = "provisional_amount")
  private BigDecimal provisionalAmount;

  protected Claim() {}

  public Claim(String refNumber, UUID patientId, UUID hospitalId) {
    this.refNumber = refNumber;
    this.patientId = patientId;
    this.hospitalId = hospitalId;
  }

  public String getRefNumber() {
    return refNumber;
  }

  public UUID getPatientId() {
    return patientId;
  }

  public UUID getHospitalId() {
    return hospitalId;
  }

  public String getDescription() {
    return description;
  }

  public String getDoctorName() {
    return doctorName;
  }

  public boolean isPreAuth() {
    return preAuth;
  }

  public String getInsuranceCompany() {
    return insuranceCompany;
  }

  public String getTpaName() {
    return tpaName;
  }

  public UUID getAssignedTo() {
    return assignedTo;
  }

  public ClaimStatus getStatus() {
    return status;
  }

  public String getAdditionalNotes() {
    return additionalNotes;
  }

  public String getDischargeSummary() {
    return dischargeSummary;
  }

  public String getSettlementSummary() {
    return settlementSummary;
  }

  public BigDecimal getSettlementAmount() {
    return settlementAmount;
  }

  public BigDecimal getActualQuotedAmount() {
    return actualQuotedAmount;
  }

  public BigDecimal getTotalBill() {
    return totalBill;
  }

  public BigDecimal getTotalApproval() {
    return totalApproval;
  }

  public String getTransactionId() {
    return transactionId;
  }

  public BigDecimal getTds() {
    return tds;
  }

  public BigDecimal getDeduction() {
    return deduction;
  }

  public Instant getSettlementDate() {
    return settlementDate;
  }

  public Instant getUpdatedSettlementDate() {
    return updatedSettlementDate;
  }

  public Instant getDateOfAdmission() {
    return dateOfAdmission;
  }

  public Instant getDateOfDischarge() {
    return dateOfDischarge;
  }

  public String getDiagnosis() {
    return diagnosis;
  }

  public BigDecimal getProvisionalAmount() {
    return provisionalAmount;
  }

  public void setPatient(UUID patientId, UUID hospitalId) {
    this.patientId = patientId;
    this.hospitalId = hospitalId;
  }

  public void setDescription(String v) {
    this.description = v;
  }

  public void setDoctorName(String v) {
    this.doctorName = v;
  }

  public void setPreAuth(boolean v) {
    this.preAuth = v;
  }

  public void setInsuranceCompany(String v) {
    this.insuranceCompany = v;
  }

  public void setTpaName(String v) {
    this.tpaName = v;
  }

  public void setAssignedTo(UUID v) {
    this.assignedTo = v;
  }

  public void setStatus(ClaimStatus v) {
    this.status = v;
  }

  public void setAdditionalNotes(String v) {
    this.additionalNotes = v;
  }

  public void setDischargeSummary(String v) {
    this.dischargeSummary = v;
  }

  public void setSettlementSummary(String v) {
    this.settlementSummary = v;
  }

  public void setSettlementAmount(BigDecimal v) {
    this.settlementAmount = v;
  }

  public void setActualQuotedAmount(BigDecimal v) {
    this.actualQuotedAmount = v;
  }

  public void setTotalBill(BigDecimal v) {
    this.totalBill = v;
  }

  public void setTotalApproval(BigDecimal v) {
    this.totalApproval = v;
  }

  public void setTransactionId(String v) {
    this.transactionId = v;
  }

  public void setTds(BigDecimal v) {
    this.tds = v;
  }

  public void setDeduction(BigDecimal v) {
    this.deduction = v;
  }

  public void setSettlementDate(Instant v) {
    this.settlementDate = v;
  }

  public void setUpdatedSettlementDate(Instant v) {
    this.updatedSettlementDate = v;
  }

  public void setDateOfAdmission(Instant v) {
    this.dateOfAdmission = v;
  }

  public void setDateOfDischarge(Instant v) {
    this.dateOfDischarge = v;
  }

  public void setDiagnosis(String v) {
    this.diagnosis = v;
  }

  public void setProvisionalAmount(BigDecimal v) {
    this.provisionalAmount = v;
  }
}
