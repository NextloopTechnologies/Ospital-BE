package com.nextloop.ospital.identity;

import com.nextloop.ospital.platform.security.Role;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the identity module about users (ADR-017). */
public interface UserDirectory {
  /** The parts of a user other modules show: name, role and profile picture address. */
  record UserName(UUID id, String name, Role role, String profileUrl) {}

  Optional<UserName> find(UUID id);

  /** One query for many ids; unknown ids are missing from the map. */
  Map<UUID, UserName> findAll(Collection<UUID> ids);

  /** Ids of users whose name contains the text (case-insensitive), at most {@code limit}. */
  Set<UUID> idsByNameContaining(String text, int limit);

  /** Ids of all admins and super admins (who hear about new website enquiries). */
  Set<UUID> adminIds();

  /** The (first) super admin, used as the fallback recipient of claim news. */
  Optional<UUID> superAdminId();
}
