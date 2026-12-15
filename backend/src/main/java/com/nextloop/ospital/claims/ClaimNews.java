package com.nextloop.ospital.claims;

import com.nextloop.ospital.claims.ClaimEvents.Actor;
import java.util.UUID;

/**
 * One line of claim news, worded as the PoC words it. Comms turns it into a chat line and a
 * notification, audit into an activity entry. Published inside the request's transaction.
 *
 * @param addToChat true: a SYSTEM comment is added to the hospital's chat for the claim
 * @param notifyUserId who gets a notification; null when nobody is to be told (an unassigned claim,
 *     or an activity-only line)
 * @param targetType activity target, {@code InsuranceRequest} or {@code Enhancement}
 * @param targetId id of the claim, enhancement or query
 */
public record ClaimNews(
    UUID claimId,
    UUID hospitalId,
    Actor actor,
    String message,
    boolean addToChat,
    UUID notifyUserId,
    String targetType,
    UUID targetId) {}
