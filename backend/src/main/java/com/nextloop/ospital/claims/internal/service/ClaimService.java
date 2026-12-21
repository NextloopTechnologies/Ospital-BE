package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.ClaimEvents;
import com.nextloop.ospital.claims.ClaimEvents.Actor;
import com.nextloop.ospital.claims.internal.persistence.Claim;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocumentRepository;
import com.nextloop.ospital.claims.internal.persistence.ClaimQuery;
import com.nextloop.ospital.claims.internal.persistence.ClaimQueryRepository;
import com.nextloop.ospital.claims.internal.persistence.ClaimRepository;
import com.nextloop.ospital.claims.internal.persistence.ClaimStatus;
import com.nextloop.ospital.claims.internal.persistence.DocumentType;
import com.nextloop.ospital.claims.internal.persistence.Enhancement;
import com.nextloop.ospital.claims.internal.persistence.EnhancementRepository;
import com.nextloop.ospital.claims.internal.service.ClaimData.DocumentInput;
import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.HospitalApi.HospitalView;
import com.nextloop.ospital.hospitals.PatientApi;
import com.nextloop.ospital.hospitals.PatientApi.PatientView;
import com.nextloop.ospital.identity.UserDirectory;
import com.nextloop.ospital.identity.UserDirectory.UserName;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import com.nextloop.ospital.platform.paging.PageQuery;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.persistence.Like;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.storage.FileStorage;
import com.nextloop.ospital.platform.time.ApiDates;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Claims: create, list, detail, assign, edit and delete (PoC routes 16 to 21). Every request is one
 * transaction (decision Q2). Patients, hospitals and users are reached through their modules'
 * public interfaces; comments, notifications and activity are announced as events.
 */
@Service
public class ClaimService {
  private static final Logger log = LoggerFactory.getLogger(ClaimService.class);

  /** Most ids a name search may pull from another module (ADR-017, option A). */
  static final int SEARCH_CAP = 5000;

  /**
   * What create and update return: the claim's headline fields and, if documents were sent, them.
   */
  public record ClaimSummary(Claim claim, List<ClaimDocument> documents) {}

  public record ClaimFilter(
      String refNumber,
      String doctorName,
      String insuranceCompany,
      String tpaName,
      String assigneeName,
      String patientName,
      String hospitalName,
      List<ClaimStatus> status,
      String createdFrom,
      String createdTo) {}

  private final ClaimRepository claims;
  private final ClaimDocumentRepository documents;
  private final EnhancementRepository enhancements;
  private final ClaimQueryRepository queries;
  private final PatientApi patients;
  private final HospitalApi hospitals;
  private final UserDirectory users;
  private final FileStorage storage;
  private final ApplicationEventPublisher events;
  private final JdbcClient jdbc;

  ClaimService(
      ClaimRepository claims,
      ClaimDocumentRepository documents,
      EnhancementRepository enhancements,
      ClaimQueryRepository queries,
      PatientApi patients,
      HospitalApi hospitals,
      UserDirectory users,
      FileStorage storage,
      ApplicationEventPublisher events,
      JdbcClient jdbc) {
    this.claims = claims;
    this.documents = documents;
    this.enhancements = enhancements;
    this.queries = queries;
    this.patients = patients;
    this.hospitals = hospitals;
    this.users = users;
    this.storage = storage;
    this.events = events;
    this.jdbc = jdbc;
  }

  // ---------------------------------------------------------------- create

  @Transactional
  public ClaimSummary create(AuthenticatedUser caller, ClaimData in) {
    Optional<UUID> scope = scopeOf(caller);
    Parsed parsed = Parsed.of(in);
    UUID superAdmin =
        users.superAdminId().orElseThrow(() -> ApiException.badRequest("No SuperAdmin found!"));
    PatientView patient = patientInScope(in.patientId(), scope);
    if (in.documents() == null || in.documents().isEmpty()) {
      throw ApiException.badRequest("Failed to create documents!");
    }

    Claim claim = new Claim(nextRefNumber(), patient.id(), patient.hospitalId());
    apply(claim, in, parsed);
    if (claim.getStatus() == ClaimStatus.SETTLED) {
      Instant now = Instant.now();
      claim.setSettlementDate(now);
      claim.setUpdatedSettlementDate(now);
    }
    claims.saveAndFlush(claim);

    List<ClaimDocument> created = new ArrayList<>();
    for (DocumentInput d : in.documents()) {
      created.add(
          new ClaimDocument(
              d.fileName(),
              DocumentType.valueOf(d.type()),
              blankToNull(d.remark()),
              caller.id(),
              claim.getId()));
    }
    documents.saveAllAndFlush(created);

    events.publishEvent(
        new ClaimEvents.Created(
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            actor(caller),
            superAdmin,
            claim.isPreAuth(),
            created.size()));
    return new ClaimSummary(claim, created);
  }

  private String nextRefNumber() {
    long next = jdbc.sql("select nextval('claims.claim_ref_seq')").query(Long.class).single();
    return String.format(Locale.ROOT, "CLM-%05d", next);
  }

  // ------------------------------------------------------------------ list

  @Transactional(readOnly = true)
  public PagedResult<Map<String, Object>> list(
      AuthenticatedUser caller, ClaimFilter filter, PageQuery page) {
    Optional<UUID> scope = scopeOf(caller);
    Specification<Claim> spec = Specification.unrestricted();
    if (scope.isPresent()) {
      UUID hospital = scope.get();
      spec = spec.and((r, q, cb) -> cb.equal(r.get("hospitalId"), hospital));
    }
    spec = spec.and(searchByRefOrPatientOrHospital(filter));
    spec = spec.and(contains("doctorName", filter.doctorName()));
    spec = spec.and(contains("insuranceCompany", filter.insuranceCompany()));
    spec = spec.and(contains("tpaName", filter.tpaName()));
    if (notEmpty(filter.assigneeName())) {
      Set<UUID> ids = users.idsByNameContaining(filter.assigneeName(), SEARCH_CAP);
      spec = spec.and((r, q, cb) -> ids.isEmpty() ? cb.disjunction() : r.get("assignedTo").in(ids));
    }
    if (filter.status() != null && !filter.status().isEmpty()) {
      spec = spec.and((r, q, cb) -> r.get("status").in(filter.status()));
    }
    Instant from = ApiDates.parseOrNull("createdFrom", filter.createdFrom());
    Instant to = ApiDates.parseOrNull("createdTo", filter.createdTo());
    if (from != null) {
      spec = spec.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("createdAt"), from));
    }
    if (to != null) {
      spec = spec.and((r, q, cb) -> cb.lessThanOrEqualTo(r.get("createdAt"), to));
    }
    Specification<Claim> finalSpec = spec;
    PagedResult<Claim> rows =
        page.run(
            () -> claims.count(finalSpec),
            pageable -> List.copyOf(claims.findAll(finalSpec, pageable).getContent()));
    Related related = Related.load(rows.data(), patients, hospitals, users);
    return new PagedResult<>(
        rows.total(), rows.data().stream().map(c -> withRelations(c, related)).toList());
  }

  private Specification<Claim> searchByRefOrPatientOrHospital(ClaimFilter f) {
    boolean ref = notEmpty(f.refNumber());
    boolean patient = notEmpty(f.patientName());
    boolean hospital = notEmpty(f.hospitalName());
    if (!ref && !patient && !hospital) {
      return Specification.unrestricted();
    }
    Set<UUID> patientIds =
        patient ? patients.idsByNameContaining(f.patientName(), SEARCH_CAP) : Set.of();
    Set<UUID> hospitalIds =
        hospital ? hospitals.idsByNameContaining(f.hospitalName(), SEARCH_CAP) : Set.of();
    return (r, q, cb) -> {
      List<Predicate> any = new ArrayList<>();
      if (ref) {
        any.add(cb.like(cb.lower(r.get("refNumber")), Like.contains(f.refNumber()), Like.ESCAPE));
      }
      if (patient && !patientIds.isEmpty()) {
        any.add(r.get("patientId").in(patientIds));
      }
      if (hospital && !hospitalIds.isEmpty()) {
        any.add(r.get("hospitalId").in(hospitalIds));
      }
      return any.isEmpty() ? cb.disjunction() : cb.or(any.toArray(new Predicate[0]));
    };
  }

  private static Specification<Claim> contains(String field, String text) {
    if (!notEmpty(text)) {
      return Specification.unrestricted();
    }
    String like = Like.contains(text);
    return (r, q, cb) -> cb.like(cb.lower(r.get(field)), like, Like.ESCAPE);
  }

  // ---------------------------------------------------------------- detail

  @Transactional(readOnly = true)
  public Map<String, Object> get(AuthenticatedUser caller, String refNumber) {
    Claim claim = findInScope(caller, refNumber).orElseThrow(RecordNotFoundException::new);
    Related related = Related.load(List.of(claim), patients, hospitals, users);
    Map<String, Object> result = withRelations(claim, related);

    List<ClaimDocument> all = documents.findByClaimIdOrderByUploadedAtAscIdAsc(claim.getId());
    result.put(
        "documents",
        all.stream()
            .filter(d -> d.getEnhancementId() == null && d.getQueryId() == null)
            .map(this::documentJson)
            .toList());

    List<ClaimQuery> allQueries = queries.findByClaimIdOrderByRaisedAtAscIdAsc(claim.getId());
    result.put(
        "queries",
        allQueries.stream()
            .filter(q -> q.getEnhancementId() == null)
            .map(q -> queryJson(q, all))
            .toList());

    List<Map<String, Object>> enhancementJson = new ArrayList<>();
    for (Enhancement e : enhancements.findByClaimIdOrderByRaisedAtAscIdAsc(claim.getId())) {
      Map<String, Object> m = ClaimMapper.enhancement(e);
      m.put(
          "documents",
          all.stream()
              .filter(d -> e.getId().equals(d.getEnhancementId()) && d.getQueryId() == null)
              .map(this::documentJson)
              .toList());
      m.put(
          "queries",
          allQueries.stream()
              .filter(q -> e.getId().equals(q.getEnhancementId()))
              .map(q -> queryJson(q, all))
              .toList());
      enhancementJson.add(m);
    }
    result.put("enhancements", enhancementJson);
    return result;
  }

  private Map<String, Object> queryJson(ClaimQuery q, List<ClaimDocument> all) {
    Map<String, Object> m = ClaimMapper.query(q);
    m.put(
        "documents",
        all.stream()
            .filter(d -> q.getId().equals(d.getQueryId()))
            .map(this::documentJson)
            .toList());
    return m;
  }

  private Map<String, Object> documentJson(ClaimDocument d) {
    return ClaimMapper.document(d, storage.downloadUrl(d.getFileName()));
  }

  // ---------------------------------------------------------------- assign

  @Transactional
  public Map<String, Object> assign(AuthenticatedUser caller, String refNumber, String assigneeId) {
    Claim claim = claims.findByRefNumber(refNumber).orElseThrow(RecordNotFoundException::new);
    UUID assignee = parseOrNotFound(assigneeId);
    UserName name = users.find(assignee).orElseThrow(RecordNotFoundException::new);
    claim.setAssignedTo(assignee);
    claims.saveAndFlush(claim);
    events.publishEvent(
        new ClaimEvents.Assigned(
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            actor(caller),
            assignee,
            name.name()));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", claim.getId());
    result.put("refNumber", claim.getRefNumber());
    result.put("assignedTo", claim.getAssignedTo());
    return result;
  }

  // ---------------------------------------------------------------- update

  @Transactional
  public ClaimSummary update(AuthenticatedUser caller, String refNumber, ClaimData in) {
    Optional<UUID> scope = scopeOf(caller);
    Parsed parsed = Parsed.of(in);
    Claim claim =
        findInScope(caller, refNumber)
            .orElseThrow(() -> ApiException.badRequest("Invalid claim ID"));

    UUID notify;
    if (Boolean.TRUE.equals(in.isBasicClaimUpdate())) {
      notify =
          users.superAdminId().orElseThrow(() -> ApiException.badRequest("No SuperAdmin found!"));
    } else {
      notify = claim.getAssignedTo();
      if (notify == null) {
        throw ApiException.badRequest("Assign User first!");
      }
    }
    PatientView newPatient = in.patientId() == null ? null : patientInScope(in.patientId(), scope);

    ClaimStatus oldStatus = claim.getStatus();
    boolean oldPreAuth = claim.isPreAuth();
    apply(claim, in, parsed);
    if (newPatient != null) {
      claim.setPatient(newPatient.id(), newPatient.hospitalId());
    }
    if (parsed.status == ClaimStatus.SETTLED) {
      Instant now = Instant.now();
      if (in.settlementDate() == null) {
        claim.setSettlementDate(now);
      }
      claim.setUpdatedSettlementDate(now);
    }
    claims.saveAndFlush(claim);

    List<ClaimDocument> created = new ArrayList<>();
    List<ClaimDocument> edited = new ArrayList<>();
    if (in.documents() != null && !in.documents().isEmpty()) {
      for (DocumentInput d : in.documents()) {
        if (d.id() == null) {
          created.add(
              new ClaimDocument(
                  d.fileName(),
                  DocumentType.valueOf(d.type()),
                  blankToNull(d.remark()),
                  caller.id(),
                  claim.getId()));
        } else {
          ClaimDocument existing = documentOfClaim(d.id(), claim);
          existing.edit(d.fileName(), DocumentType.valueOf(d.type()), d.remark(), caller.id());
          edited.add(existing);
        }
      }
      documents.saveAllAndFlush(created);
      documents.saveAllAndFlush(edited);
    }

    boolean statusChanged = in.status() != null && oldStatus != parsed.status;
    boolean preAuthChanged = in.isPreAuth() != null && in.isPreAuth() != oldPreAuth;
    events.publishEvent(
        new ClaimEvents.Updated(
            claim.getId(),
            claim.getRefNumber(),
            claim.getHospitalId(),
            actor(caller),
            notify,
            statusChanged ? oldStatus.name() : null,
            statusChanged ? parsed.status.name() : null,
            preAuthChanged ? in.isPreAuth() : null,
            created.size(),
            edited.size()));

    boolean documentsSent = in.documents() != null && !in.documents().isEmpty();
    List<ClaimDocument> returned = null;
    if (documentsSent) {
      returned = new ArrayList<>(created);
      returned.addAll(edited);
    }
    return new ClaimSummary(claim, returned);
  }

  private ClaimDocument documentOfClaim(String id, Claim claim) {
    UUID uuid;
    try {
      uuid = UUID.fromString(id);
    } catch (RuntimeException e) {
      throw ApiException.badRequest("Invalid document ID: " + id);
    }
    return documents
        .findById(uuid)
        .filter(d -> claim.getId().equals(d.getClaimId()))
        .orElseThrow(() -> ApiException.badRequest("Invalid document ID: " + id));
  }

  // ---------------------------------------------------------------- delete

  @Transactional
  public Map<String, Object> delete(AuthenticatedUser caller, String refNumber) {
    scopeOf(caller);
    Claim claim =
        findInScope(caller, refNumber)
            .filter(c -> c.getStatus() == ClaimStatus.DRAFT)
            .orElseThrow(() -> ApiException.badRequest("Claim not found or not a draft claim!"));
    if (enhancements.existsByClaimId(claim.getId()) || queries.existsByClaimId(claim.getId())) {
      throw ApiException.conflict("The claim has enhancements or queries and cannot be deleted");
    }
    List<ClaimDocument> docs = documents.findByClaimIdOrderByUploadedAtAscIdAsc(claim.getId());
    documents.deleteAll(docs);
    documents.flush();
    claims.delete(claim);
    claims.flush();
    removeFiles(docs.stream().map(ClaimDocument::getFileName).toList());
    events.publishEvent(
        new ClaimEvents.Deleted(
            claim.getId(), claim.getRefNumber(), claim.getHospitalId(), actor(caller)));
    return ClaimMapper.scalars(claim);
  }

  private void removeFiles(Collection<String> keys) {
    if (keys.isEmpty()) {
      return;
    }
    try {
      storage.delete(keys);
    } catch (RuntimeException e) {
      log.error("Could not delete claim files: {}", e.getMessage());
    }
  }

  // --------------------------------------------------------------- helpers

  /** Hospital the caller is limited to (empty for admins); a manager without one gets 403. */
  static Optional<UUID> scopeOf(AuthenticatedUser caller) {
    if (caller.isManagerWithoutHospital()) {
      throw ApiException.forbidden("No hospital assigned to this user");
    }
    return caller.hospitalScope();
  }

  private Optional<Claim> findInScope(AuthenticatedUser caller, String refNumber) {
    Optional<UUID> scope = scopeOf(caller);
    return claims
        .findByRefNumber(refNumber)
        .filter(c -> scope.isEmpty() || scope.get().equals(c.getHospitalId()));
  }

  private PatientView patientInScope(String patientId, Optional<UUID> scope) {
    UUID id;
    try {
      id = UUID.fromString(patientId);
    } catch (RuntimeException e) {
      throw ApiException.badRequest("Invalid patient ID");
    }
    return patients
        .find(id)
        .filter(p -> scope.isEmpty() || scope.get().equals(p.hospitalId()))
        .orElseThrow(() -> ApiException.badRequest("Invalid patient ID"));
  }

  private Map<String, Object> withRelations(Claim claim, Related related) {
    Map<String, Object> m = ClaimMapper.scalars(claim);
    PatientView patient = related.patients.get(claim.getPatientId());
    Map<String, Object> patientJson = new LinkedHashMap<>();
    patientJson.put("id", claim.getPatientId());
    patientJson.put("name", patient == null ? null : patient.name());
    HospitalView hospital = patient == null ? null : related.hospitals.get(patient.hospitalId());
    if (hospital == null) {
      patientJson.put("hospital", null);
    } else {
      Map<String, Object> h = new LinkedHashMap<>();
      h.put("id", hospital.id());
      h.put("name", hospital.name());
      h.put("rateListFileNames", hospital.rateListFileNames());
      h.put(
          "rateListUrls",
          hospital.rateListFileNames().stream()
              .map(storage::downloadUrl)
              .filter(java.util.Objects::nonNull)
              .toList());
      patientJson.put("hospital", h);
    }
    m.put("patient", patientJson);
    UserName assignee =
        claim.getAssignedTo() == null ? null : related.users.get(claim.getAssignedTo());
    if (assignee == null) {
      m.put("assignee", null);
    } else {
      Map<String, Object> a = new LinkedHashMap<>();
      a.put("id", assignee.id());
      a.put("name", assignee.name());
      m.put("assignee", a);
    }
    return m;
  }

  /** Copies the fields that were sent onto the claim. */
  private static void apply(Claim c, ClaimData in, Parsed p) {
    if (in.description() != null) c.setDescription(in.description());
    if (in.isPreAuth() != null) c.setPreAuth(in.isPreAuth());
    if (in.doctorName() != null) c.setDoctorName(in.doctorName());
    if (in.tpaName() != null) c.setTpaName(in.tpaName());
    if (in.insuranceCompany() != null) c.setInsuranceCompany(in.insuranceCompany());
    if (p.status != null) c.setStatus(p.status);
    if (in.additionalNotes() != null) c.setAdditionalNotes(in.additionalNotes());
    if (in.dischargeSummary() != null) c.setDischargeSummary(in.dischargeSummary());
    if (in.settlementSummary() != null) c.setSettlementSummary(in.settlementSummary());
    if (in.transactionId() != null) c.setTransactionId(in.transactionId());
    if (in.diagnosis() != null) c.setDiagnosis(in.diagnosis());
    if (in.settlementAmount() != null) c.setSettlementAmount(p.settlementAmount);
    if (in.actualQuotedAmount() != null) c.setActualQuotedAmount(p.actualQuotedAmount);
    if (in.totalBill() != null) c.setTotalBill(p.totalBill);
    if (in.totalApproval() != null) c.setTotalApproval(p.totalApproval);
    if (in.tds() != null) c.setTds(p.tds);
    if (in.deduction() != null) c.setDeduction(p.deduction);
    if (in.provisionalAmount() != null) c.setProvisionalAmount(p.provisionalAmount);
    if (p.settlementDate != null) c.setSettlementDate(p.settlementDate);
    if (p.updatedSettlementDate != null) c.setUpdatedSettlementDate(p.updatedSettlementDate);
    if (p.dateOfAdmission != null) c.setDateOfAdmission(p.dateOfAdmission);
    if (p.dateOfDischarge != null) c.setDateOfDischarge(p.dateOfDischarge);
  }

  private static boolean notEmpty(String s) {
    return s != null && !s.isEmpty();
  }

  private static String blankToNull(String s) {
    return s == null || s.isEmpty() ? null : s;
  }

  private static UUID parseOrNotFound(String text) {
    try {
      return UUID.fromString(text);
    } catch (RuntimeException e) {
      throw new RecordNotFoundException();
    }
  }

  private static Actor actor(AuthenticatedUser caller) {
    return new Actor(caller.id(), caller.name());
  }

  /** Request values turned into types; any bad value is reported before anything is written. */
  private static final class Parsed {
    ClaimStatus status;
    java.math.BigDecimal settlementAmount;
    java.math.BigDecimal actualQuotedAmount;
    java.math.BigDecimal totalBill;
    java.math.BigDecimal totalApproval;
    java.math.BigDecimal tds;
    java.math.BigDecimal deduction;
    java.math.BigDecimal provisionalAmount;
    Instant settlementDate;
    Instant updatedSettlementDate;
    Instant dateOfAdmission;
    Instant dateOfDischarge;

    static Parsed of(ClaimData in) {
      Parsed p = new Parsed();
      if (in.status() != null) p.status = ClaimStatus.valueOf(in.status());
      p.settlementAmount = Money.parseOrNull("settlementAmount", in.settlementAmount());
      p.actualQuotedAmount = Money.parseOrNull("actualQuotedAmount", in.actualQuotedAmount());
      p.totalBill = Money.parseOrNull("totalBill", in.totalBill());
      p.totalApproval = Money.parseOrNull("totalApproval", in.totalApproval());
      p.tds = Money.parseOrNull("tds", in.tds());
      p.deduction = Money.parseOrNull("deduction", in.deduction());
      p.provisionalAmount = Money.parseOrNull("provisionalAmount", in.provisionalAmount());
      p.settlementDate = ApiDates.parseOrNull("settlementDate", in.settlementDate());
      p.updatedSettlementDate =
          ApiDates.parseOrNull("updatedSettlementDate", in.updatedSettlementDate());
      p.dateOfAdmission = ApiDates.parseOrNull("dateOfAdmission", in.dateOfAdmission());
      p.dateOfDischarge = ApiDates.parseOrNull("dateOfDischarge", in.dateOfDischarge());
      return p;
    }
  }

  /** The patients, hospitals and users that a page of claims points at, fetched in bulk. */
  private record Related(
      Map<UUID, PatientView> patients,
      Map<UUID, HospitalView> hospitals,
      Map<UUID, UserName> users) {
    static Related load(
        List<Claim> rows, PatientApi patientApi, HospitalApi hospitalApi, UserDirectory userApi) {
      Set<UUID> patientIds = new HashSet<>();
      Set<UUID> assigneeIds = new HashSet<>();
      for (Claim c : rows) {
        patientIds.add(c.getPatientId());
        if (c.getAssignedTo() != null) assigneeIds.add(c.getAssignedTo());
      }
      Map<UUID, PatientView> byPatient = patientApi.findAll(patientIds);
      Set<UUID> hospitalIds = new HashSet<>();
      byPatient
          .values()
          .forEach(
              p -> {
                if (p.hospitalId() != null) hospitalIds.add(p.hospitalId());
              });
      return new Related(byPatient, hospitalApi.findAll(hospitalIds), userApi.findAll(assigneeIds));
    }
  }
}
