package com.nextloop.ospital.hospitals.internal.service;

import com.nextloop.ospital.hospitals.PatientApi;
import com.nextloop.ospital.hospitals.internal.persistence.Patient;
import com.nextloop.ospital.hospitals.internal.persistence.PatientRepository;
import com.nextloop.ospital.platform.persistence.Like;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PatientDirectory implements PatientApi {
  private final PatientRepository patients;

  PatientDirectory(PatientRepository patients) {
    this.patients = patients;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PatientView> find(UUID id) {
    return patients.findById(id).map(PatientDirectory::view);
  }

  @Override
  @Transactional(readOnly = true)
  public long countCreatedBetween(UUID hospitalId, java.time.Instant from, java.time.Instant to) {
    return hospitalId == null
        ? patients.countByCreatedAtBetween(from, to)
        : patients.countByHospitalIdAndCreatedAtBetween(hospitalId, from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, PatientView> findAll(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return patients.findAllById(ids).stream()
        .map(PatientDirectory::view)
        .collect(Collectors.toMap(PatientView::id, Function.identity()));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> idsByNameContaining(String text, int limit) {
    return new LinkedHashSet<>(
        patients.idsByNamePattern(Like.contains(text), PageRequest.of(0, limit)));
  }

  private static PatientView view(Patient p) {
    return new PatientView(p.getId(), p.getName(), p.getHospitalId());
  }
}
