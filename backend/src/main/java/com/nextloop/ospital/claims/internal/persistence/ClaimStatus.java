package com.nextloop.ospital.claims.internal.persistence;

public enum ClaimStatus {
  PENDING,
  SENT_TO_TPA,
  DRAFT,
  QUERIED,
  APPROVED,
  DENIED,
  ENHANCEMENT,
  DISCHARGED,
  SETTLED
}
