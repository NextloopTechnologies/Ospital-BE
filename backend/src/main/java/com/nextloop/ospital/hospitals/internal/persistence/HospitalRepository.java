package com.nextloop.ospital.hospitals.internal.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HospitalRepository extends JpaRepository<Hospital, UUID> {
  long countByCreatedAtBetween(java.time.Instant from, java.time.Instant to);

  @org.springframework.data.jpa.repository.Query(
      "select h.id from Hospital h where lower(h.name) like :pattern escape '\\'")
  java.util.List<UUID> idsByNamePattern(
      @org.springframework.data.repository.query.Param("pattern") String pattern,
      org.springframework.data.domain.Pageable limit);
}
