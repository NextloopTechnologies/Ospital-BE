package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.hospitals.PatientClaimSummaries;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Answers the hospitals module's question "how many claims does each patient have". */
@Component
class ClaimPatientSummaries implements PatientClaimSummaries {
  private final JdbcClient jdbc;

  ClaimPatientSummaries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, ClaimSummary> summarize(Collection<UUID> patientIds) {
    Map<UUID, ClaimSummary> result = new HashMap<>();
    if (patientIds.isEmpty()) {
      return result;
    }
    jdbc.sql(
            "select patient_id, count(*) as claim_count, min(ref_number) as ref_number,"
                + " bool_and(status = 'DRAFT') as all_draft"
                + " from claims.claim where patient_id in (:ids) group by patient_id")
        .param("ids", patientIds)
        .query(
            (rs, i) ->
                result.put(
                    rs.getObject("patient_id", UUID.class),
                    new ClaimSummary(
                        rs.getLong("claim_count"),
                        rs.getString("ref_number"),
                        rs.getBoolean("all_draft"))))
        .list();
    return result;
  }
}
