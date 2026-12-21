package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.files.FileOwners;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A profile picture counts as the file of that user and of the hospital the user works for. */
@Component
class UserFileOwners implements FileOwners {
  private final JdbcClient jdbc;

  UserFileOwners(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isReferencedBy(String key, UUID hospitalId, UUID userId) {
    return jdbc.sql(
            "select exists (select 1 from identity.app_user where id in (:hospital, :user) and profile_file_name = :key)")
        .param("key", key)
        .param("hospital", hospitalId)
        .param("user", userId)
        .query(Boolean.class)
        .single();
  }
}
