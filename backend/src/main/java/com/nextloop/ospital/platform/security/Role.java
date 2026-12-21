package com.nextloop.ospital.platform.security;

/** The four roles of the system (same names as the PoC). */
public enum Role {
  SUPER_ADMIN,
  ADMIN,
  HOSPITAL_MANAGER,
  HOSPITAL;

  public boolean isAdmin() {
    return this == SUPER_ADMIN || this == ADMIN;
  }
}
