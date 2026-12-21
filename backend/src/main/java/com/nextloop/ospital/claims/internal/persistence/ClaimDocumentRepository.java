package com.nextloop.ospital.claims.internal.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, UUID> {
  List<ClaimDocument> findByClaimIdOrderByUploadedAtAscIdAsc(UUID claimId);

  List<ClaimDocument> findByFileNameIn(Collection<String> fileNames);
}
