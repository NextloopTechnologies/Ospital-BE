package com.nextloop.ospital.hospitals;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What other modules may ask the hospitals module (ADR-017): plain ids in, small views out. A
 * hospital shares its id with the HOSPITAL login in the identity module.
 */
public interface HospitalApi {
  /** Hospital data other modules may read. */
  record HospitalView(UUID id, String name, String hospitalName, List<String> rateListFileNames) {}

  /** Creates the hospital row. Call it before inserting the login that points at it. */
  void create(UUID id, String name, String hospitalName, List<String> rateListFileNames);

  Optional<HospitalView> find(UUID id);

  /** One query for many ids; unknown ids are missing from the map. */
  Map<UUID, HospitalView> findAll(Collection<UUID> ids);

  /** Ids of hospitals whose name contains the text (case-insensitive), at most {@code limit}. */
  java.util.Set<UUID> idsByNameContaining(String text, int limit);

  /** How many hospitals were created between the two instants, both included. */
  long countCreatedBetween(java.time.Instant from, java.time.Instant to);

  /** Changes only what is not null. */
  void update(UUID id, String name, String hospitalName, List<String> rateListFileNames);
}
