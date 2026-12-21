package com.nextloop.ospital.hospitals.internal.service;

import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.HospitalApi.HospitalView;
import com.nextloop.ospital.hospitals.PatientClaimSummaries;
import com.nextloop.ospital.hospitals.PatientClaimSummaries.ClaimSummary;
import com.nextloop.ospital.hospitals.internal.persistence.Patient;
import com.nextloop.ospital.hospitals.internal.persistence.PatientRepository;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import com.nextloop.ospital.platform.paging.PageQuery;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.persistence.Like;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.storage.FileStorage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Patients of a hospital. Hospital-level callers only ever see their own hospital's patients. */
@Service
public class PatientService {
  public record NewPatient(String name, int age, String fileName, String url, String hospitalId) {}

  /** Null means "leave as is". */
  public record PatientChanges(String name, Integer age, String fileName, String url) {}

  public record PatientFilter(String name, Integer age, String hospitalId) {}

  public record DropdownPatient(UUID id, String name, String hospitalName) {}

  /** A patient with the claim facts the list shows. */
  public record PatientRow(
      Patient patient, long claimCount, String singleClaimRefNumber, boolean claimIsDraft) {}

  private static final Logger log = LoggerFactory.getLogger(PatientService.class);

  private final FileStorage storage;
  private final PatientRepository patients;
  private final HospitalApi hospitals;
  private final ObjectProvider<PatientClaimSummaries> claims;

  PatientService(
      PatientRepository patients,
      HospitalApi hospitals,
      ObjectProvider<PatientClaimSummaries> claims,
      FileStorage storage) {
    this.storage = storage;
    this.patients = patients;
    this.hospitals = hospitals;
    this.claims = claims;
  }

  @Transactional
  public Patient create(AuthenticatedUser caller, NewPatient in) {
    UUID hospital;
    Optional<UUID> scope = scopeOf(caller);
    if (scope.isPresent()) {
      hospital = scope.get();
    } else {
      if (in.hospitalId() == null) {
        throw ApiException.badRequest("HospitalId is required for ADMIN/SUPER_ADMIN");
      }
      hospital = parseOrNotFound(in.hospitalId());
    }
    hospitals.find(hospital).orElseThrow(RecordNotFoundException::new);
    return patients.saveAndFlush(
        new Patient(in.name(), in.age(), in.url(), in.fileName(), hospital));
  }

  /** The 20 newest patients in scope. */
  @Transactional(readOnly = true)
  public List<DropdownPatient> dropdown(
      AuthenticatedUser caller, String search, String hospitalId) {
    Specification<Patient> spec = inScope(caller, hospitalId);
    if (search != null && !search.isEmpty()) {
      String like = Like.contains(search);
      spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("name")), like, Like.ESCAPE));
    }
    List<Patient> rows =
        patients
            .findAll(
                spec,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))))
            .getContent();
    Map<UUID, HospitalView> byId =
        hospitals.findAll(
            rows.stream().map(Patient::getHospitalId).filter(java.util.Objects::nonNull).toList());
    return rows.stream()
        .map(
            p -> {
              HospitalView h = p.getHospitalId() == null ? null : byId.get(p.getHospitalId());
              return new DropdownPatient(p.getId(), p.getName(), h == null ? null : h.name());
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public PagedResult<PatientRow> list(
      AuthenticatedUser caller, PatientFilter filter, PageQuery page) {
    Specification<Patient> spec = inScope(caller, filter.hospitalId());
    if (filter.name() != null && !filter.name().isEmpty()) {
      String like = Like.contains(filter.name());
      spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("name")), like, Like.ESCAPE));
    }
    if (filter.age() != null) {
      spec = spec.and((r, q, cb) -> cb.equal(r.get("age"), filter.age()));
    }
    Specification<Patient> finalSpec = spec;
    PagedResult<Patient> rows =
        page.run(
            () -> patients.count(finalSpec),
            pageable -> List.copyOf(patients.findAll(finalSpec, pageable).getContent()));
    Map<UUID, ClaimSummary> summaries =
        summarize(rows.data().stream().map(Patient::getId).toList());
    List<PatientRow> data =
        rows.data().stream()
            .map(
                p -> {
                  ClaimSummary s = summaries.get(p.getId());
                  long count = s == null ? 0 : s.count();
                  return new PatientRow(
                      p,
                      count,
                      count == 1 ? s.singleRefNumber() : null,
                      count == 1 && s.singleIsDraft());
                })
            .toList();
    return new PagedResult<>(rows.total(), data);
  }

  @Transactional(readOnly = true)
  public Patient get(AuthenticatedUser caller, UUID id) {
    return find(caller, id);
  }

  @Transactional
  public Patient update(AuthenticatedUser caller, UUID id, PatientChanges in) {
    Patient patient = find(caller, id);
    if (in.name() != null) patient.setName(in.name());
    if (in.age() != null) patient.setAge(in.age());
    if (in.fileName() != null) patient.setFileName(in.fileName());
    if (in.url() != null) patient.setUrl(in.url());
    return patients.saveAndFlush(patient);
  }

  @Transactional
  public Patient delete(AuthenticatedUser caller, UUID id) {
    Patient patient = find(caller, id);
    ClaimSummary summary = summarize(List.of(id)).get(id);
    if (summary != null && summary.count() > 0) {
      throw ApiException.badRequest("Cannot delete patient with existing claims");
    }
    patients.delete(patient);
    patients.flush();
    if (patient.getFileName() != null) {
      try {
        storage.delete(List.of(patient.getFileName()));
      } catch (RuntimeException e) {
        // the PoC answered 500 here after the row was gone; the patient is deleted, so only log it
        log.error("Could not delete the file of patient {}: {}", id, e.getMessage());
      }
    }
    return patient;
  }

  /** The patient if it exists and is in the caller's scope, otherwise 404. */
  Patient find(AuthenticatedUser caller, UUID id) {
    Optional<UUID> scope = scopeOf(caller); // first: a manager without a hospital is a 400
    Patient patient = patients.findById(id).orElseThrow(RecordNotFoundException::new);
    if (scope.isPresent() && !scope.get().equals(patient.getHospitalId())) {
      throw new RecordNotFoundException();
    }
    return patient;
  }

  private Map<UUID, ClaimSummary> summarize(Collection<UUID> ids) {
    PatientClaimSummaries provider = claims.getIfAvailable();
    return provider == null || ids.isEmpty() ? Map.of() : provider.summarize(ids);
  }

  /**
   * Hospital whose patients the caller may see; empty for admins. A manager without a hospital is a
   * 400 (as in the PoC), never "see everything".
   */
  private static Optional<UUID> scopeOf(AuthenticatedUser caller) {
    if (caller.isManagerWithoutHospital()) {
      throw ApiException.badRequest(caller.role() + " should have hospitalId");
    }
    return caller.hospitalScope();
  }

  private static Specification<Patient> inScope(AuthenticatedUser caller, String adminHospitalId) {
    Optional<UUID> scope = scopeOf(caller);
    UUID hospital = scope.orElse(null);
    if (hospital == null && adminHospitalId != null && !adminHospitalId.isEmpty()) {
      hospital = parseOrNoMatch(adminHospitalId);
    }
    UUID wanted = hospital;
    if (wanted == null
        && scope.isEmpty()
        && (adminHospitalId == null || adminHospitalId.isEmpty())) {
      return Specification.unrestricted();
    }
    return (r, q, cb) -> wanted == null ? cb.disjunction() : cb.equal(r.get("hospitalId"), wanted);
  }

  private static UUID parseOrNotFound(String text) {
    try {
      return UUID.fromString(text);
    } catch (RuntimeException e) {
      throw new RecordNotFoundException();
    }
  }

  /** A hospital id that is not a UUID matches nothing. */
  private static UUID parseOrNoMatch(String text) {
    try {
      return UUID.fromString(text);
    } catch (RuntimeException e) {
      return null;
    }
  }
}
