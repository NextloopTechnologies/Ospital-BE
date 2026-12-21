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

  /** An enhancement was raised on a claim. {@code assigneeId} is null when nobody is assigned. */
  public record EnhancementRaised(
      UUID enhancementId,
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID assigneeId,
      int documentCount) {}

  /** An enhancement was edited; status values are null when the status did not change. */
  public record EnhancementUpdated(
      UUID enhancementId,
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID assigneeId,
      String oldStatus,
      String newStatus,
      int documentsAdded,
      int documentsModified) {}

  /** A query was raised on a claim or on one of its enhancements. */
  public record QueryRaised(
      UUID queryId,
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID assigneeId,
      boolean forEnhancement,
      int documentCount) {}

  /**
   * A query was edited; {@code resolved} is true when the request marked it resolved. The PoC logs
   * query edits under the target type "Enhancement" (decision Q9); audit keeps that label.
   */
  public record QueryUpdated(
      UUID queryId,
      UUID claimId,
      String refNumber,
      UUID hospitalId,
      Actor actor,
      UUID assigneeId,
      boolean forEnhancement,
      boolean resolved,
      int documentsAdded,
      int documentsModified) {}

  /** A draft claim was deleted. */
  public record Deleted(UUID claimId, String refNumber, UUID hospitalId, Actor actor) {}
}
