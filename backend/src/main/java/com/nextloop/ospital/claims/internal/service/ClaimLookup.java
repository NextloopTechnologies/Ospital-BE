package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.ClaimApi;
import com.nextloop.ospital.claims.internal.persistence.ClaimRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClaimLookup implements ClaimApi {
  private final ClaimRepository claims;

  ClaimLookup(ClaimRepository claims) {
    this.claims = claims;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean exists(UUID claimId) {
    return claims.existsById(claimId);
  }
}
