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

/** A file attached to a claim, an enhancement or a query (the file itself is in storage). */
@Entity
@Table(schema = "claims", name = "document")
public class ClaimDocument extends BaseEntity {
  private String url;

  @Column(name = "file_name", nullable = false)
  private String fileName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private DocumentType type;

  private String remark;

  @Column(name = "uploaded_by")
  private UUID uploadedBy;

  @Column(name = "claim_id")
  private UUID claimId;

  @Column(name = "enhancement_id")
  private UUID enhancementId;

  @Column(name = "query_id")
  private UUID queryId;

  @Column(name = "uploaded_at", updatable = false)
  private Instant uploadedAt;

  protected ClaimDocument() {}

  public ClaimDocument(
      String fileName, DocumentType type, String remark, UUID uploadedBy, UUID claimId) {
    this.fileName = fileName;
    this.type = type;
    this.remark = remark;
    this.uploadedBy = uploadedBy;
    this.claimId = claimId;
  }

  /** A document of an enhancement or a query; it also belongs to the claim. */
  public ClaimDocument(
      String fileName,
      DocumentType type,
      String remark,
      UUID uploadedBy,
      UUID claimId,
      UUID enhancementId,
      UUID queryId) {
    this(fileName, type, remark, uploadedBy, claimId);
    this.enhancementId = enhancementId;
    this.queryId = queryId;
  }

  @PrePersist
  void onCreate() {
    uploadedAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public String getUrl() {
    return url;
  }

  public String getFileName() {
    return fileName;
  }

  public DocumentType getType() {
    return type;
  }

  public String getRemark() {
    return remark;
  }

  public UUID getUploadedBy() {
    return uploadedBy;
  }

  public UUID getClaimId() {
    return claimId;
  }

  public UUID getEnhancementId() {
    return enhancementId;
  }

  public UUID getQueryId() {
    return queryId;
  }

  public Instant getUploadedAt() {
    return uploadedAt;
  }

  public void edit(String fileName, DocumentType type, String remark, UUID uploadedBy) {
    this.fileName = fileName;
    this.type = type;
    if (remark != null && !remark.isEmpty()) {
      this.remark = remark;
    }
    this.uploadedBy = uploadedBy;
  }
}
