package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.HospitalApi.HospitalView;
import com.nextloop.ospital.identity.internal.persistence.AppUser;
import com.nextloop.ospital.identity.internal.persistence.AppUserRepository;
import com.nextloop.ospital.identity.internal.service.UserView.HospitalRef;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import com.nextloop.ospital.platform.paging.PageQuery;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.persistence.Like;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.security.Role;
import com.nextloop.ospital.platform.storage.FileStorage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Users and their hospital data. Hospital rows are reached only through {@link HospitalApi}. */
@Service
public class UserService {
  /** Fields a client may send when creating a user. */
  public record NewUser(
      String name,
      String email,
      String password,
      Role role,
      String hospitalId,
      String hospitalName,
      String address,
      String profileFileName,
      String profileUrl,
      List<String> rateListFileNames) {}

  /** Fields a client may change; null means "leave as is". */
  public record UserChanges(
      String name,
      Role role,
      String hospitalId,
      String hospitalName,
      String address,
      String profileFileName,
      String profileUrl,
      List<String> rateListFileNames) {}

  public record UserFilter(String name, String email, Role role) {}

  public record DropdownUser(UUID id, String name, Role role) {}

  private static final String SUPERADMIN_LOCKED = "SUPERADMIN role can't be modified!";

  private final AppUserRepository users;
  private final HospitalApi hospitals;
  private static final Logger log = LoggerFactory.getLogger(UserService.class);

  private final PasswordEncoder passwordEncoder;
  private final FileStorage storage;

  UserService(
      AppUserRepository users,
      HospitalApi hospitals,
      PasswordEncoder passwordEncoder,
      FileStorage storage) {
    this.storage = storage;
    this.users = users;
    this.hospitals = hospitals;
    this.passwordEncoder = passwordEncoder;
  }

  @Transactional
  public UserView create(NewUser in) {
    UUID managerHospital = null;
    if (in.role() == Role.HOSPITAL_MANAGER) {
      managerHospital = hospitalIdOrNotFound(in.hospitalId());
      if (users.existsByHospitalIdAndRole(managerHospital, Role.HOSPITAL_MANAGER)) {
        throw ApiException.badRequest("Manager already exists for this hospital");
      }
    }
    String email = in.email().toLowerCase(Locale.ROOT);
    if (users.existsByEmail(email)) {
      throw ApiException.badRequest("Email already in use");
    }
    UUID id = UUID.randomUUID();
    AppUser user =
        new AppUser(id, email, passwordEncoder.encode(in.password()), in.name(), in.role());
    user.setAddress(in.address());
    user.setProfileFileName(in.profileFileName());
    user.setProfileUrl(in.profileUrl());
    if (in.role() == Role.HOSPITAL) {
      // the hospital row comes first: the login points at it (V7)
      hospitals.create(
          id,
          in.name(),
          in.hospitalName(),
          in.rateListFileNames() == null ? List.of() : in.rateListFileNames());
      user.setHospitalId(id);
    } else if (managerHospital != null) {
      user.setHospitalId(managerHospital);
    }
    users.saveAndFlush(user);
    return viewOf(user);
  }

  /** Also used by register: creates an ADMIN, HOSPITAL or HOSPITAL_MANAGER login. */
  @Transactional
  public UserView register(String email, String password, String name, Role role) {
    return create(new NewUser(name, email, password, role, null, null, null, null, null, null));
  }

  @Transactional(readOnly = true)
  public PagedResult<UserView> list(UserFilter filter, PageQuery page) {
    Specification<AppUser> spec = Specification.unrestricted();
    if (filter.name() != null && !filter.name().isEmpty()) {
      String like = Like.contains(filter.name());
      spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("name")), like, Like.ESCAPE));
    }
    if (filter.email() != null && !filter.email().isEmpty()) {
      String like = Like.contains(filter.email());
      spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("email")), like, Like.ESCAPE));
    }
    if (filter.role() != null) {
      spec = spec.and((r, q, cb) -> cb.equal(r.get("role"), filter.role()));
    }
    Specification<AppUser> finalSpec = spec;
    PagedResult<AppUser> rows =
        page.run(
            () -> users.count(finalSpec),
            pageable -> List.copyOf(users.findAll(finalSpec, pageable).getContent()));
    Map<UUID, HospitalView> byId = hospitalsFor(rows.data());
    return new PagedResult<>(rows.total(), rows.data().stream().map(u -> viewOf(u, byId)).toList());
  }

  /** The 20 newest users that match; super admins are removed afterwards (as in the PoC). */
  @Transactional(readOnly = true)
  public List<DropdownUser> dropdown(String search, Role role) {
    Specification<AppUser> spec = Specification.unrestricted();
    if (search != null && !search.isEmpty()) {
      String like = Like.contains(search);
      spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("name")), like, Like.ESCAPE));
    }
    if (role != null) {
      spec = spec.and((r, q, cb) -> cb.equal(r.get("role"), role));
    }
    return users
        .findAll(
            spec,
            PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))))
        .stream()
        .filter(u -> u.getRole() != Role.SUPER_ADMIN)
        .map(u -> new DropdownUser(u.getId(), u.getName(), u.getRole()))
        .toList();
  }

  /**
   * Admins read anyone. A hospital reads itself and its managers, a manager itself and its hospital
   * (decision Q6; the PoC let every user read every user).
   */
  @Transactional(readOnly = true)
  public UserView get(AuthenticatedUser caller, UUID id) {
    AppUser user = users.findById(id).orElseThrow(RecordNotFoundException::new);
    if (!caller.isAdmin() && !mayRead(caller, user)) {
      throw ApiException.forbidden("Access denied: insufficient permission");
    }
    return viewOf(user);
  }

  private static boolean mayRead(AuthenticatedUser caller, AppUser target) {
    if (target.getId().equals(caller.id())) {
      return true;
    }
    return caller
        .hospitalScope()
        .map(hospital -> target.getId().equals(hospital) || hospital.equals(target.getHospitalId()))
        .orElse(false);
  }

  @Transactional
  public UserView update(AuthenticatedUser caller, UUID id, UserChanges in) {
    AppUser user = users.findById(id).orElseThrow(RecordNotFoundException::new);
    if (user.getRole() == Role.SUPER_ADMIN) {
      throw ApiException.badRequest(SUPERADMIN_LOCKED);
    }
    boolean admin = caller.isAdmin();
    if (!admin && !id.equals(caller.id())) {
      throw ApiException.forbidden("You can only update your own profile");
    }
    // hospital-level callers may never change role or hospital (silently dropped, as in the PoC)
    Role newRole = admin ? in.role() : null;
    String newHospitalId = admin ? in.hospitalId() : null;

    if (in.name() != null) user.setName(in.name());
    if (in.address() != null) user.setAddress(in.address());
    if (in.profileFileName() != null) user.setProfileFileName(in.profileFileName());
    if (in.profileUrl() != null) user.setProfileUrl(in.profileUrl());

    if (newRole != null && newRole != user.getRole()) {
      if (newRole == Role.HOSPITAL || user.getRole() == Role.HOSPITAL) {
        throw ApiException.badRequest("The role cannot be changed to or from HOSPITAL");
      }
      user.setRole(newRole);
      if (newRole == Role.ADMIN) {
        user.setHospitalId(null);
      }
    }
    if (user.getRole() == Role.HOSPITAL_MANAGER && newHospitalId != null) {
      user.setHospitalId(hospitalIdOrNotFound(newHospitalId));
    }
    if (user.getRole() == Role.HOSPITAL_MANAGER && user.getHospitalId() == null) {
      throw ApiException.badRequest("hospitalId must be provided if role is HOSPITAL_MANAGER");
    }
    if (user.getRole() == Role.HOSPITAL) {
      hospitals.update(user.getId(), in.name(), in.hospitalName(), in.rateListFileNames());
    }
    users.saveAndFlush(user);
    return viewOf(user);
  }

  /** Deletes the login; the database removes a hospital's row, managers and notifications. */
  @Transactional
  public UserView delete(UUID id) {
    AppUser user = users.findById(id).orElseThrow(RecordNotFoundException::new);
    if (user.getRole() == Role.SUPER_ADMIN) {
      throw ApiException.badRequest(SUPERADMIN_LOCKED);
    }
    UserView view = viewOf(user);
    users.delete(user);
    users.flush();
    removeFiles(view);
    return view;
  }

  /** Removes the profile picture and rate lists from storage; a storage failure is only logged. */
  private void removeFiles(UserView deleted) {
    List<String> keys = new ArrayList<>(deleted.rateListFileNames());
    if (deleted.profileFileName() != null) {
      keys.add(deleted.profileFileName());
    }
    if (keys.isEmpty()) {
      return;
    }
    try {
      storage.delete(keys);
    } catch (RuntimeException e) {
      log.error("Could not delete the files of user {}: {}", deleted.id(), e.getMessage());
    }
  }

  private UUID hospitalIdOrNotFound(String text) {
    UUID id;
    try {
      id = UUID.fromString(text);
    } catch (RuntimeException e) {
      throw new RecordNotFoundException();
    }
    hospitals.find(id).orElseThrow(RecordNotFoundException::new);
    return id;
  }

  private UserView viewOf(AppUser user) {
    return viewOf(user, hospitalsFor(List.of(user)));
  }

  private Map<UUID, HospitalView> hospitalsFor(List<AppUser> rows) {
    Set<UUID> ids = new HashSet<>();
    for (AppUser u : rows) {
      if (u.getHospitalId() != null) {
        ids.add(u.getHospitalId());
      }
    }
    return hospitals.findAll(ids);
  }

  private static UserView viewOf(AppUser u, Map<UUID, HospitalView> byId) {
    HospitalView own = u.getRole() == Role.HOSPITAL ? byId.get(u.getId()) : null;
    HospitalView works =
        u.getRole() == Role.HOSPITAL_MANAGER && u.getHospitalId() != null
            ? byId.get(u.getHospitalId())
            : null;
    return new UserView(
        u.getId(),
        u.getName(),
        u.getEmail(),
        u.getAddress(),
        own == null ? null : own.hospitalName(),
        u.getProfileFileName(),
        u.getProfileUrl(),
        own == null ? new ArrayList<>() : own.rateListFileNames(),
        works == null ? null : new HospitalRef(works.id(), works.name()),
        u.getRole());
  }
}
