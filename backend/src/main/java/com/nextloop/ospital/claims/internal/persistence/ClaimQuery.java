package com.nextloop.ospital.claims.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A question the insurer (TPA) raised on a claim or one of its enhancements. */
@Entity
@Table(schema = "claims", name = "query")
public class ClaimQuery extends BaseEntity {
  @Column(name = "claim_id", nullable = false)
  private UUID claimId;

  @Column(name = "enhancement_id")
  private UUID enhancementId;

  private String notes;

  @Column(name = "resolved_remarks")
  private String resolvedRemarks;

  @Column(name = "is_resolved", nullable = false)
  private boolean resolved;

  @Column(name = "raised_at", updatable = false)
  private Instant raisedAt;

  protected ClaimQuery() {}

  public ClaimQuery(UUID claimId, UUID enhancementId, String notes) {
    this.claimId = claimId;
    this.enhancementId = enhancementId;
    this.notes = notes;
  }

  @PrePersist
  void onCreate() {
    raisedAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public UUID getClaimId() {
    return claimId;
  }

  public UUID getEnhancementId() {
    return enhancementId;
  }

  public String getNotes() {
    return notes;
  }

  public String getResolvedRemarks() {
    return resolvedRemarks;
  }

  public boolean isResolved() {
    return resolved;
  }

  public Instant getRaisedAt() {
    return raisedAt;
  }

  public void setNotes(String value) {
    this.notes = value;
  }

  public void setResolvedRemarks(String value) {
    this.resolvedRemarks = value;
  }

  public void setResolved(boolean value) {
    this.resolved = value;
  }
}
