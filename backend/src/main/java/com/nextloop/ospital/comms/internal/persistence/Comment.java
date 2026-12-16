package com.nextloop.ospital.comms.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A chat line of a claim, or of a hospital's manager chat (type HOSPITAL_NOTE). */
@Entity
@Table(schema = "comms", name = "comment")
public class Comment extends BaseEntity {
  @Column(nullable = false)
  private String text;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private CommentType type;

  @Column(name = "claim_id")
  private UUID claimId;

  @Column(name = "hospital_id")
  private UUID hospitalId;

  @Column(name = "file_url")
  private String fileUrl;

  @Column(name = "is_read", nullable = false)
  private boolean read;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at", updatable = false)
  private Instant createdAt;

  protected Comment() {}

  public Comment(
      String text,
      CommentType type,
      UUID claimId,
      UUID hospitalId,
      String fileUrl,
      boolean read,
      UUID createdBy) {
    this.text = text;
    this.type = type;
    this.claimId = claimId;
    this.hospitalId = hospitalId;
    this.fileUrl = fileUrl;
    this.read = read;
    this.createdBy = createdBy;
  }

  @PrePersist
  void onCreate() {
    createdAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public String getText() {
    return text;
  }

  public CommentType getType() {
    return type;
  }

  public UUID getClaimId() {
    return claimId;
  }

  public UUID getHospitalId() {
    return hospitalId;
  }

  public String getFileUrl() {
    return fileUrl;
  }

  public boolean isRead() {
    return read;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
