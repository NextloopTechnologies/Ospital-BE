package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.identity.UserDirectory;
import com.nextloop.ospital.identity.internal.persistence.AppUser;
import com.nextloop.ospital.identity.internal.persistence.AppUserRepository;
import com.nextloop.ospital.platform.persistence.Like;
import com.nextloop.ospital.platform.security.Role;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserDirectoryService implements UserDirectory {
  private final AppUserRepository users;

  UserDirectoryService(AppUserRepository users) {
    this.users = users;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UserName> find(UUID id) {
    return users.findById(id).map(UserDirectoryService::name);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, UserName> findAll(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return users.findAllById(ids).stream()
        .map(UserDirectoryService::name)
        .collect(Collectors.toMap(UserName::id, Function.identity()));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> idsByNameContaining(String text, int limit) {
    return new LinkedHashSet<>(
        users.idsByNamePattern(Like.contains(text), PageRequest.of(0, limit)));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> adminIds() {
    return users.findByRoleIn(java.util.List.of(Role.SUPER_ADMIN, Role.ADMIN)).stream()
        .map(AppUser::getId)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> superAdminId() {
    return users.findFirstByRoleOrderByCreatedAtAsc(Role.SUPER_ADMIN).map(AppUser::getId);
  }

  private static UserName name(AppUser u) {
    return new UserName(u.getId(), u.getName(), u.getRole(), u.getProfileUrl());
  }
}
