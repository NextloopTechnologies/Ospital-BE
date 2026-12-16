package com.nextloop.ospital.claims.internal.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnhancementRepository extends JpaRepository<Enhancement, UUID> {
  List<Enhancement> findByClaimIdOrderByRaisedAtAscIdAsc(UUID claimId);

  boolean existsByClaimId(UUID claimId);
}
