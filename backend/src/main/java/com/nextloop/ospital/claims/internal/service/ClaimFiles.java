package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.files.ClaimDocumentAccess;
import com.nextloop.ospital.files.FileOwners;
import com.nextloop.ospital.files.FileRecords;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** What the files module may ask the claims module about documents. */
@Component
class ClaimFiles implements ClaimDocumentAccess, FileOwners, FileRecords {
  private final JdbcClient jdbc;

  ClaimFiles(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean canDownload(String key, Optional<UUID> hospitalScope) {
    return exists(key, hospitalScope.orElse(null));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isReferencedBy(String key, UUID hospitalId, UUID userId) {
    return exists(key, hospitalId);
  }

  @Override
  @Transactional
  public void forget(Collection<String> keys) {
    if (!keys.isEmpty()) {
      jdbc.sql("delete from claims.document where file_name in (:keys)")
          .param("keys", keys)
          .update();
    }
  }

  /** A document with this file name on a claim (of the hospital, when one is given). */
  private boolean exists(String key, UUID hospitalId) {
    return jdbc.sql(
            "select exists (select 1 from claims.document d join claims.claim c on c.id = d.claim_id"
                + " where d.file_name = :key and (cast(:hospital as uuid) is null or c.hospital_id = cast(:hospital as uuid)))")
        .param("key", key)
        .param("hospital", hospitalId)
        .query(Boolean.class)
        .single();
  }
}
