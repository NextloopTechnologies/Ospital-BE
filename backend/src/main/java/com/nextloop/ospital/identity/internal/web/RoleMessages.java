package com.nextloop.ospital.identity.internal.web;

/** Validation texts shared by the request records (same wording as the PoC). */
final class RoleMessages {
  static final String ANY_ROLE =
      "role must be one of the following values: SUPER_ADMIN, ADMIN, HOSPITAL_MANAGER, HOSPITAL";
  static final String NO_SUPER_ADMIN = "SUPERADMIN cannot be created manually";
  static final String ANY_ROLE_REGEX = "SUPER_ADMIN|ADMIN|HOSPITAL_MANAGER|HOSPITAL";
  static final String CREATABLE_ROLE_REGEX = "ADMIN|HOSPITAL|HOSPITAL_MANAGER";

  private RoleMessages() {}
}
