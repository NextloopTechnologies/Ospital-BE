package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.ClaimEvents;
import com.nextloop.ospital.claims.ClaimEvents.Actor;
import com.nextloop.ospital.claims.internal.persistence.Claim;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.persistence.ClaimQuery;
import com.nextloop.ospital.claims.internal.persistence.ClaimQueryRepository;
import com.nextloop.ospital.claims.internal.persistence.ClaimRepository;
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

/** Queries raised by the insurer on a claim or an enhancement (PoC routes 24 and 25). */
@Service
public class QueryService {
  /** Fields of a query request; null means "not sent". */
  public record QueryData(
      String claimId,
      String enhancementId,
      String notes,
      String resolvedRemarks,
      Boolean isResolved,
      List<DocumentInput> documents) {}

  public record QueryResult(ClaimQuery query, String refNumber, List<ClaimDocument> documents) {}

  private final ClaimQueryRepository queries;
  private final ClaimRepository claims;
  private final EnhancementRepository enhancements;
  private final ChildDocuments childDocuments;
  private final ApplicationEventPublisher events;

  QueryService(
      ClaimQueryRepository queries,
      ClaimRepository claims,
      EnhancementRepository enhancements,
      ChildDocuments childDocuments,
      ApplicationEventPublisher events) {
    this.queries = queries;
    this.claims = claims;
    this.enhancements = enhancements;
    this.childDocuments = childDocuments;
    this.events = events;
  }

  @Transactional
  public QueryResult create(AuthenticatedUser caller, QueryData in) {
    Optional<UUID> scope = ClaimService.scopeOf(caller);
    if ((in.resolvedRemarks() != null && !in.resolvedRemarks().isEmpty())
        || Boolean.TRUE.equals(in.isResolved())) {
      throw ApiException.badRequest("Resolved details can't be added on create!");
    }
    Claim claim =
        EnhancementService.parse(in.claimId())
            .flatMap(claims::findById)
            .filter(c -> scope.isEmpty() || scope.get().equals(c.getHospitalId()))
            .orElseThrow(() -> ApiException.badRequest("Invalid claim ID"));
    UUID enhancementId = null;
    if (in.enhancementId() != null && !in.enhancementId().isEmpty()) {
      enhancementId =
          EnhancementService.parse(in.enhancementId())
              .flatMap(enhancements::findById)
              .filter(e -> e.getClaimId().equals(claim.getId()))
              .orElseThrow(() -> ApiException.badRequest("Invalid enhancement ID"))
              .getId();
    }
    if (in.documents() == null || in.documents().isEmpty()) {
      throw ApiException.badRequest("Failed to create documents!");
    }
    ClaimQuery query =
        queries.saveAndFlush(new ClaimQuery(claim.getId(), enhancementId, in.notes()));
    Changes changes =
        childDocuments.apply(
            in.documents(), claim.getId(), enhancementId, query.getId(), caller.id(), d -> false);
    events.publishEvent(
        new ClaimEvents.QueryRaised(
            query.getId(),
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            new Actor(caller.id(), caller.name()),
            claim.getAssignedTo(),
            enhancementId != null,
            changes.created().size()));
    return new QueryResult(query, claim.getRefNumber(), changes.created());
  }

  @Transactional
  public QueryResult update(AuthenticatedUser caller, String id, QueryData in) {
    Optional<UUID> scope = ClaimService.scopeOf(caller);
    ClaimQuery query =
        EnhancementService.parse(id)
            .flatMap(queries::findById)
            .filter(
                q ->
                    scope.isEmpty()
                        || claims
                            .findById(q.getClaimId())
                            .map(c -> scope.get().equals(c.getHospitalId()))
                            .orElse(false))
            .orElseThrow(() -> ApiException.badRequest("Invalid query ID"));
    Claim claim = claims.findById(query.getClaimId()).orElseThrow();

    if (in.notes() != null) query.setNotes(in.notes());
    if (in.resolvedRemarks() != null) query.setResolvedRemarks(in.resolvedRemarks());
    if (in.isResolved() != null) query.setResolved(in.isResolved());
    queries.saveAndFlush(query);

    Changes changes = null;
    if (in.documents() != null && !in.documents().isEmpty()) {
      changes =
          childDocuments.apply(
              in.documents(),
              claim.getId(),
              query.getEnhancementId(),
              query.getId(),
              caller.id(),
              d -> query.getId().equals(d.getQueryId()));
    }
    events.publishEvent(
        new ClaimEvents.QueryUpdated(
            query.getId(),
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            new Actor(caller.id(), caller.name()),
            claim.getAssignedTo(),
            query.getEnhancementId() != null,
            Boolean.TRUE.equals(in.isResolved()),
            changes == null ? 0 : changes.created().size(),
            changes == null ? 0 : changes.edited().size()));
    return new QueryResult(query, claim.getRefNumber(), changes == null ? null : changes.all());
  }
}
