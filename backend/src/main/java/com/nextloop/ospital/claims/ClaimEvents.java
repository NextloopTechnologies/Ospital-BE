package com.nextloop.ospital.claims;

import java.util.UUID;

/**
 * Facts the claims module announces. Other modules (comms for comments and notifications, audit for
 * the activity log) react to them, so claims does not know who is interested (ADR-017).
 */
public final class ClaimEvents {
  private ClaimEvents() {}

  /** The person who did it. */
  public record Actor(UUID id, String name) {}

  /** A claim was created. {@code superAdminId} is who must be told. */
  public record Created(
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID superAdminId,
      boolean preAuthDone,
      int documentCount) {}

  /** A claim was assigned to {@code assigneeId}. */
  public record Assigned(
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID assigneeId,
      String assigneeName) {}

  /**
   * A claim was edited. {@code notifyUserId} is the assignee, or the super admin for a basic edit.
   * Old and new values are null when that field did not change.
   */
  public record Updated(
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID notifyUserId,
      String oldStatus,
      String newStatus,
      Boolean newPreAuth,
      int documentsAdded,
      int documentsModified) {}

  /** A draft claim was deleted. */
  public record Deleted(UUID claimId, String refNumber, UUID hospitalId, Actor actor) {}
}
