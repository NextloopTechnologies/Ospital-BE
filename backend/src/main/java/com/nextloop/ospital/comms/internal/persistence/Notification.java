package com.nextloop.ospital.comms.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A message in one user's bell list. */
@Entity
@Table(schema = "comms", name = "notification")
public class Notification extends BaseEntity {
  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private String message;

  @Column(name = "is_read", nullable = false)
  private boolean read;

  @Column(name = "created_at", updatable = false)
  private Instant createdAt;

  protected Notification() {}

  public Notification(UUID userId, String message) {
    this.userId = userId;
    this.message = message;
  }

  @PrePersist
  void onCreate() {
    createdAt = com.nextloop.ospital.platform.time.MonotonicClock.now();
  }

  public UUID getUserId() {
    return userId;
  }

  public String getMessage() {
    return message;
  }

  public boolean isRead() {
    return read;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
