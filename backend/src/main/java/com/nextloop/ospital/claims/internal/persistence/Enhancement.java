package com.nextloop.ospital.claims.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** An extension of a hospital stay raised on a claim. */
@Entity
@Table(schema = "claims", name = "enhancement")
public class Enhancement extends BaseEntity {
  @Column(name = "claim_id", nullable = false)
  private UUID claimId;

  @Column(name = "number_of_days", nullable = false)
  private int numberOfDays;

  @Column(name = "doctor_name")
  private String doctorName;

  @Column(name = "raised_at", updatable = false)
  private Instant raisedAt;

  @Column(name = "responded_at")
  private Instant respondedAt;

  private String notes;

  @Column(name = "discharge_summary")
  private String dischargeSummary;

  @Column(name = "settlement_summary")
  private String settlementSummary;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ClaimStatus status = ClaimStatus.PENDING;

  protected Enhancement() {}

  public Enhancement(
      UUID claimId,
      int numberOfDays,
      String doctorName,
      String notes,
      String dischargeSummary,
      String settlementSummary) {
    this.claimId = claimId;
    this.numberOfDays = numberOfDays;
    this.doctorName = doctorName;
    this.notes = notes;
    this.dischargeSummary = dischargeSummary;
    this.settlementSummary = settlementSummary;
  }

  @PrePersist
  void onCreate() {
    raisedAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public UUID getClaimId() {
    return claimId;
  }

  public int getNumberOfDays() {
    return numberOfDays;
  }

  public String getDoctorName() {
    return doctorName;
  }

  public Instant getRaisedAt() {
    return raisedAt;
  }

  public Instant getRespondedAt() {
    return respondedAt;
  }

  public String getNotes() {
    return notes;
  }

  public String getDischargeSummary() {
    return dischargeSummary;
  }

  public String getSettlementSummary() {
    return settlementSummary;
  }

  public ClaimStatus getStatus() {
    return status;
  }

  public void setNumberOfDays(int value) {
    this.numberOfDays = value;
  }

  public void setDoctorName(String value) {
    this.doctorName = value;
  }

  public void setNotes(String value) {
    this.notes = value;
  }

  public void setDischargeSummary(String value) {
    this.dischargeSummary = value;
  }

  public void setSettlementSummary(String value) {
    this.settlementSummary = value;
  }

  public void setStatus(ClaimStatus value) {
    this.status = value;
  }
}
