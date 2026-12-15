package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.ClaimEvents;
import com.nextloop.ospital.claims.ClaimEvents.Actor;
import com.nextloop.ospital.claims.ClaimNews;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns what happened to a claim into the lines the PoC wrote to the chat, the notifications and
 * the activity log, with the same wording and the same recipients. A "pair" is a chat line for one
 * person plus a notification for another, as the PoC's two helper calls did.
 *
 * <p>Listeners here run in the publisher's transaction, so a failed request leaves no news behind.
 */
@Component
class ClaimNewsTranslator {
  private static final String CLAIM = "InsuranceRequest";
  private static final String ENHANCEMENT = "Enhancement";

  private final ApplicationEventPublisher events;

  ClaimNewsTranslator(ApplicationEventPublisher events) {
    this.events = events;
  }

  @EventListener
  void on(ClaimEvents.Created e) {
    String ref = e.refNumber();
    String created = e.actor().name() + " created claim " + ref;
    chat(e.claimId(), e.hospitalId(), e.actor(), created, e.actor().id());
    tell(e.claimId(), e.hospitalId(), e.actor(), created, e.superAdminId());
    if (e.preAuthDone()) {
      chat(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          e.actor().name() + " marked pre-auth as done for " + ref,
          e.superAdminId());
    }
    String docs = e.actor().name() + " uploaded " + e.documentCount() + " document(s) for " + ref;
    chat(e.claimId(), e.hospitalId(), e.actor(), docs, e.actor().id());
    tell(e.claimId(), e.hospitalId(), e.actor(), docs, e.superAdminId());
  }

  @EventListener
  void on(ClaimEvents.Assigned e) {
    String message =
        e.actor().name() + " has assigned " + e.refNumber() + " to " + e.assigneeName() + ".";
    chat(e.claimId(), e.hospitalId(), e.actor(), message, e.hospitalId());
    tell(e.claimId(), e.hospitalId(), e.actor(), message, e.assigneeId());
  }

  @EventListener
  void on(ClaimEvents.Updated e) {
    String who = e.actor().name();
    String ref = e.refNumber();
    activity(
        e.claimId(), e.hospitalId(), e.actor(), who + " updated claim " + ref, CLAIM, e.claimId());
    if (e.newStatus() != null) {
      pair(
          e,
          who + " updated status from " + e.oldStatus() + " to " + e.newStatus() + " for " + ref);
    }
    if (e.newPreAuth() != null) {
      pair(
          e, who + " marked pre-auth as " + (e.newPreAuth() ? "done" : "not done") + " for " + ref);
    }
    if (e.documentsAdded() > 0) {
      pair(e, who + " added " + e.documentsAdded() + " document(s) for " + ref);
    }
    if (e.documentsModified() > 0) {
      pair(e, who + " modified " + e.documentsModified() + " document(s) for " + ref);
    }
  }

  private void pair(ClaimEvents.Updated e, String message) {
    chat(e.claimId(), e.hospitalId(), e.actor(), message, e.notifyUserId());
    tell(e.claimId(), e.hospitalId(), e.actor(), message, e.hospitalId());
  }

  @EventListener
  void on(ClaimEvents.EnhancementRaised e) {
    String who = e.actor().name();
    String created = who + " created enhancement for claim " + e.refNumber();
    chat(e.claimId(), e.hospitalId(), e.actor(), created, e.hospitalId());
    tell(e.claimId(), e.hospitalId(), e.actor(), created, e.assigneeId());
    String docs =
        who
            + " uploaded "
            + e.documentCount()
            + " document(s) for "
            + e.refNumber()
            + "'s enhancement.";
    chat(e.claimId(), e.hospitalId(), e.actor(), docs, e.assigneeId());
    tell(e.claimId(), e.hospitalId(), e.actor(), docs, e.hospitalId());
  }

  @EventListener
  void on(ClaimEvents.EnhancementUpdated e) {
    String who = e.actor().name();
    String suffix = e.refNumber() + "'s enhancement.";
    activity(
        e.claimId(),
        e.hospitalId(),
        e.actor(),
        who + " updated enhancement for claim " + e.refNumber(),
        ENHANCEMENT,
        e.enhancementId());
    if (e.newStatus() != null) {
      childPair(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          who + " updated status from " + e.oldStatus() + " to " + e.newStatus() + " for " + suffix,
          e.assigneeId());
    }
    if (e.documentsAdded() > 0) {
      childPair(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          who + " added " + e.documentsAdded() + " document(s) for " + suffix,
          e.assigneeId());
    }
    if (e.documentsModified() > 0) {
      childPair(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          who + " modified " + e.documentsModified() + " document(s) for " + suffix,
          e.assigneeId());
    }
  }

  @EventListener
  void on(ClaimEvents.QueryRaised e) {
    String who = e.actor().name();
    String kind = e.forEnhancement() ? "enhancement query" : "query";
    String created = who + " created " + kind + " for claim " + e.refNumber();
    chat(e.claimId(), e.hospitalId(), e.actor(), created, e.hospitalId());
    tell(e.claimId(), e.hospitalId(), e.actor(), created, e.assigneeId());
    String docs =
        who
            + " uploaded "
            + e.documentCount()
            + " document(s) for "
            + e.refNumber()
            + "'s "
            + kind
            + ".";
    chat(e.claimId(), e.hospitalId(), e.actor(), docs, e.assigneeId());
    tell(e.claimId(), e.hospitalId(), e.actor(), docs, e.hospitalId());
  }

  @EventListener
  void on(ClaimEvents.QueryUpdated e) {
    String who = e.actor().name();
    String kind = e.forEnhancement() ? "enhancement query" : "query";
    // the PoC logs query edits under the target type "Enhancement" (decision Q9)
    activity(
        e.claimId(),
        e.hospitalId(),
        e.actor(),
        who + " updated " + kind + " for claim " + e.refNumber(),
        ENHANCEMENT,
        e.queryId());
    if (e.resolved()) {
      String message = who + " has marked " + kind + " as resolved for claim " + e.refNumber();
      chat(e.claimId(), e.hospitalId(), e.actor(), message, e.hospitalId());
      tell(e.claimId(), e.hospitalId(), e.actor(), message, e.assigneeId());
    }
    // the PoC's document lines say "query" whatever the kind (its code reads a field that is never
    // set)
    String suffix = e.refNumber() + "'s query.";
    if (e.documentsAdded() > 0) {
      childPair(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          who + " added " + e.documentsAdded() + " document(s) for " + suffix,
          e.assigneeId());
    }
    if (e.documentsModified() > 0) {
      childPair(
          e.claimId(),
          e.hospitalId(),
          e.actor(),
          who + " modified " + e.documentsModified() + " document(s) for " + suffix,
          e.assigneeId());
    }
  }

  /** Chat line for the assignee, notification for the hospital (enhancement and query edits). */
  private void childPair(UUID claim, UUID hospital, Actor actor, String message, UUID assignee) {
    chat(claim, hospital, actor, message, assignee);
    tell(claim, hospital, actor, message, hospital);
  }

  private void chat(UUID claim, UUID hospital, Actor actor, String message, UUID notify) {
    events.publishEvent(new ClaimNews(claim, hospital, actor, message, true, notify, CLAIM, claim));
  }

  private void tell(UUID claim, UUID hospital, Actor actor, String message, UUID notify) {
    events.publishEvent(
        new ClaimNews(claim, hospital, actor, message, false, notify, CLAIM, claim));
  }

  private void activity(
      UUID claim, UUID hospital, Actor actor, String message, String targetType, UUID targetId) {
    events.publishEvent(
        new ClaimNews(claim, hospital, actor, message, false, null, targetType, targetId));
  }
}
