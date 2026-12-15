package com.nextloop.ospital.identity.internal.persistence;

import com.nextloop.ospital.platform.security.Role;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AppUserRepository
    extends JpaRepository<AppUser, UUID>, JpaSpecificationExecutor<AppUser> {
  Optional<AppUser> findByEmail(String email);

  boolean existsByEmail(String email);

  boolean existsByHospitalIdAndRole(UUID hospitalId, Role role);

  @org.springframework.data.jpa.repository.Query(
      "select u.id from AppUser u where lower(u.name) like :pattern escape '\\'")
  java.util.List<UUID> idsByNamePattern(
      @org.springframework.data.repository.query.Param("pattern") String pattern,
      org.springframework.data.domain.Pageable limit);

  Optional<AppUser> findFirstByRoleOrderByCreatedAtAsc(Role role);

  java.util.List<AppUser> findByRoleIn(java.util.Collection<Role> roles);
}
