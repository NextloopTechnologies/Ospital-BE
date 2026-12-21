package com.nextloop.ospital.platform.security;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The logged-in caller, available to controllers with {@code @AuthenticationPrincipal}. {@code
 * hospitalId} is only set for a HOSPITAL_MANAGER (as in the PoC); use {@link #hospitalScope()} to
 * decide which hospital's data the caller may see.
 */
public record AuthenticatedUser(
    UUID id, String email, String name, Role role, UUID hospitalId, Set<String> permissions) {

  /**
   * Hospital whose data the caller may see: a HOSPITAL sees its own id, a manager the hospital it
   * belongs to, admins see all (empty). A manager without a hospital gets an empty-hospital marker
   * from {@link #isManagerWithoutHospital()}: callers must fail closed.
   */
  public Optional<UUID> hospitalScope() {
    return switch (role) {
      case HOSPITAL -> Optional.of(id);
      case HOSPITAL_MANAGER -> Optional.ofNullable(hospitalId);
      default -> Optional.empty();
    };
  }

  public boolean isManagerWithoutHospital() {
    return role == Role.HOSPITAL_MANAGER && hospitalId == null;
  }

  public boolean isAdmin() {
    return role.isAdmin();
  }
}
