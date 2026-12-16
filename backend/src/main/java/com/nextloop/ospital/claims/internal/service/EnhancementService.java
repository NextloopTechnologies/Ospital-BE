package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.ClaimEvents;
import com.nextloop.ospital.claims.ClaimEvents.Actor;
import com.nextloop.ospital.claims.internal.persistence.Claim;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.persistence.ClaimRepository;
import com.nextloop.ospital.claims.internal.persistence.ClaimStatus;
import com.nextloop.ospital.claims.internal.persistence.Enhancement;
import com.nextloop.ospital.claims.internal.persistence.EnhancementRepository;
import com.nextloop.ospital.claims.internal.service.ChildDocuments.Changes;
import com.nextloop.ospital.claims.internal.service.ClaimData.DocumentInput;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enhancements: extra days raised on a claim (PoC routes 22 and 23). One transaction per request.
 */
@Service
public class EnhancementService {
  /** Fields of an enhancement request; null means "not sent". */
  public record EnhancementData(
      String claimId,
      Integer numberOfDays,
      String doctorName,
      String notes,
      String status,
      String dischargeSummary,
      String settlementSummary,
      List<DocumentInput> documents) {}

  /**
   * The enhancement, its claim's reference and the documents the request touched (null if none
   * sent).
   */
  public record EnhancementResult(
      Enhancement enhancement, String refNumber, List<ClaimDocument> documents) {}

  private final EnhancementRepository enhancements;
  private final ClaimRepository claims;
  private final ChildDocuments childDocuments;
  private final ApplicationEventPublisher events;

  EnhancementService(
      EnhancementRepository enhancements,
      ClaimRepository claims,
      ChildDocuments childDocuments,
      ApplicationEventPublisher events) {
    this.enhancements = enhancements;
    this.claims = claims;
    this.childDocuments = childDocuments;
    this.events = events;
  }

  @Transactional
  public EnhancementResult create(AuthenticatedUser caller, EnhancementData in) {
    Optional<UUID> scope = ClaimService.scopeOf(caller);
    if (in.status() != null) {
      throw ApiException.badRequest("No status are allowed on create!");
    }
    Claim claim = claimInScope(in.claimId(), scope);
    if (in.documents() == null || in.documents().isEmpty()) {
      throw ApiException.badRequest("Failed to create documents!");
    }
    Enhancement enhancement =
        enhancements.saveAndFlush(
            new Enhancement(
                claim.getId(),
                in.numberOfDays(),
                in.doctorName(),
                in.notes(),
                in.dischargeSummary(),
                in.settlementSummary()));
    Changes changes =
        childDocuments.apply(
            in.documents(), claim.getId(), enhancement.getId(), null, caller.id(), d -> false);
    events.publishEvent(
        new ClaimEvents.EnhancementRaised(
            enhancement.getId(),
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            new Actor(caller.id(), caller.name()),
            claim.getAssignedTo(),
            changes.created().size()));
    return new EnhancementResult(enhancement, claim.getRefNumber(), changes.created());
  }

  @Transactional
  public EnhancementResult update(AuthenticatedUser caller, String id, EnhancementData in) {
    Optional<UUID> scope = ClaimService.scopeOf(caller);
    Enhancement enhancement = enhancementInScope(id, scope);
    Claim claim = claims.findById(enhancement.getClaimId()).orElseThrow();

    ClaimStatus oldStatus = enhancement.getStatus();
    if (in.numberOfDays() != null) enhancement.setNumberOfDays(in.numberOfDays());
    if (in.doctorName() != null) enhancement.setDoctorName(in.doctorName());
    if (in.notes() != null) enhancement.setNotes(in.notes());
    if (in.dischargeSummary() != null) enhancement.setDischargeSummary(in.dischargeSummary());
    if (in.settlementSummary() != null) enhancement.setSettlementSummary(in.settlementSummary());
    if (in.status() != null) enhancement.setStatus(ClaimStatus.valueOf(in.status()));
    enhancements.saveAndFlush(enhancement);

    Changes changes = null;
    if (in.documents() != null && !in.documents().isEmpty()) {
      changes =
          childDocuments.apply(
              in.documents(),
              claim.getId(),
              enhancement.getId(),
              null,
              caller.id(),
              d -> enhancement.getId().equals(d.getEnhancementId()));
    }
    boolean statusChanged = in.status() != null && oldStatus != enhancement.getStatus();
    events.publishEvent(
        new ClaimEvents.EnhancementUpdated(
            enhancement.getId(),
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            new Actor(caller.id(), caller.name()),
            claim.getAssignedTo(),
            statusChanged ? oldStatus.name() : null,
            statusChanged ? enhancement.getStatus().name() : null,
            changes == null ? 0 : changes.created().size(),
            changes == null ? 0 : changes.edited().size()));
    return new EnhancementResult(
        enhancement, claim.getRefNumber(), changes == null ? null : changes.all());
  }

  private Claim claimInScope(String claimId, Optional<UUID> scope) {
    return parse(claimId)
        .flatMap(claims::findById)
        .filter(c -> scope.isEmpty() || scope.get().equals(c.getHospitalId()))
        .orElseThrow(() -> ApiException.badRequest("Invalid claim ID"));
  }

  private Enhancement enhancementInScope(String id, Optional<UUID> scope) {
    return parse(id)
        .flatMap(enhancements::findById)
        .filter(
            e ->
                scope.isEmpty()
                    || claims
                        .findById(e.getClaimId())
                        .map(c -> scope.get().equals(c.getHospitalId()))
                        .orElse(false))
        .orElseThrow(() -> ApiException.badRequest("Invalid enhancement ID"));
  }

  static Optional<UUID> parse(String id) {
    try {
      return Optional.of(UUID.fromString(id));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }
}
