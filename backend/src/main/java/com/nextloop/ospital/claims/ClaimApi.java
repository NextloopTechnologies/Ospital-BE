package com.nextloop.ospital.claims;

import java.util.UUID;

/** What other modules may ask the claims module (ADR-017). */
public interface ClaimApi {
  boolean exists(UUID claimId);
}
