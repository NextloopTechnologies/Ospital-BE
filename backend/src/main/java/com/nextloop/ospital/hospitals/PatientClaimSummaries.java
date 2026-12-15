package com.nextloop.ospital.hospitals;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port the claims module implements: how many claims each patient has. The patient list shows it
 * but the claims data belongs to claims (ADR-017), so hospitals asks through this interface and
 * claims depends on hospitals, never the other way round. Without an implementation every patient
 * has no claims.
 */
public interface PatientClaimSummaries {
  /** {@code singleRefNumber} and {@code singleIsDraft} are only meaningful when count is 1. */
  record ClaimSummary(long count, String singleRefNumber, boolean singleIsDraft) {}

  /** Patients without claims may be missing from the map. */
  Map<UUID, ClaimSummary> summarize(Collection<UUID> patientIds);
}
