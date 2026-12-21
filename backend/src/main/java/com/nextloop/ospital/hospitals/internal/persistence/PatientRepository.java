package com.nextloop.ospital.hospitals.internal.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PatientRepository
    extends JpaRepository<Patient, UUID>, JpaSpecificationExecutor<Patient> {
  long countByCreatedAtBetween(java.time.Instant from, java.time.Instant to);

  long countByHospitalIdAndCreatedAtBetween(
      UUID hospitalId, java.time.Instant from, java.time.Instant to);

  @org.springframework.data.jpa.repository.Query(
      "select p.id from Patient p where lower(p.name) like :pattern escape '\\'")
  java.util.List<UUID> idsByNamePattern(
      @org.springframework.data.repository.query.Param("pattern") String pattern,
      org.springframework.data.domain.Pageable limit);
}
