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
}
