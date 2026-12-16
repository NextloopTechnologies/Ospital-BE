package com.nextloop.ospital.audit.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Who did what to which record. Plain ids and text only: it must outlive what it describes. */
@Entity
@Table(schema = "audit", name = "activity_log")
public class ActivityLog extends BaseEntity {
  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private String action;

  @Column(name = "target_type", nullable = false)
  private String targetType;

  @Column(name = "target_id", nullable = false)
  private String targetId;

  @Column(name = "occurred_at", updatable = false)
  private Instant occurredAt;

  protected ActivityLog() {}

  public ActivityLog(UUID userId, String action, String targetType, String targetId) {
    this.userId = userId;
    this.action = action;
    this.targetType = targetType;
    this.targetId = targetId;
  }

  @PrePersist
  void onCreate() {
    occurredAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public UUID getUserId() {
    return userId;
  }

  public String getAction() {
    return action;
  }

  public String getTargetType() {
    return targetType;
  }

  public String getTargetId() {
    return targetId;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }
}
