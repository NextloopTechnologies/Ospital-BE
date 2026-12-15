package com.nextloop.ospital.hospitals.internal.service;

import com.nextloop.ospital.files.FileOwners;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Patient files and hospital rate lists count as the hospital's own files. */
@Component
class HospitalFileOwners implements FileOwners {
  private final JdbcClient jdbc;

  HospitalFileOwners(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isReferencedBy(String key, UUID hospitalId, UUID userId) {
    return jdbc.sql(
            "select exists (select 1 from hospitals.patient where file_name = :key and hospital_id = :hospital)"
                + " or exists (select 1 from hospitals.hospital where id in (:hospital, :user) and :key = any(rate_list_file_names))")
        .param("key", key)
        .param("hospital", hospitalId)
        .param("user", userId)
        .query(Boolean.class)
        .single();
  }
}
