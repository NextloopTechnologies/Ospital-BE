package com.nextloop.ospital.claims.internal.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimQueryRepository extends JpaRepository<ClaimQuery, UUID> {
  List<ClaimQuery> findByClaimIdOrderByRaisedAtAscIdAsc(UUID claimId);

  boolean existsByClaimId(UUID claimId);
}
