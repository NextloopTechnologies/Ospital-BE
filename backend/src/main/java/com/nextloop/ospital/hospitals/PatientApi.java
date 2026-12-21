package com.nextloop.ospital.hospitals;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What the claims module may ask the hospitals module about patients (ADR-017). */
public interface PatientApi {
  record PatientView(UUID id, String name, UUID hospitalId) {}

  Optional<PatientView> find(UUID id);

  /** Patients created between the two instants (both included); one hospital, or all when null. */
  long countCreatedBetween(UUID hospitalId, java.time.Instant from, java.time.Instant to);

  /** One query for many ids; unknown ids are missing from the map. */
  Map<UUID, PatientView> findAll(Collection<UUID> ids);

  /** Ids of patients whose name contains the text (case-insensitive), at most {@code limit}. */
  Set<UUID> idsByNameContaining(String text, int limit);
}
