package com.nextloop.ospital.identity.internal.web;

import com.nextloop.ospital.identity.internal.service.UserService;
import com.nextloop.ospital.identity.internal.service.UserService.DropdownUser;
import com.nextloop.ospital.identity.internal.service.UserService.NewUser;
import com.nextloop.ospital.identity.internal.service.UserService.UserChanges;
import com.nextloop.ospital.identity.internal.service.UserService.UserFilter;
import com.nextloop.ospital.identity.internal.service.UserView;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.security.Role;
import com.nextloop.ospital.platform.storage.FileUrlProvider;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/users")
class UserController {
  private final UserService service;
  private final FileUrlProvider files;

  UserController(UserService service, FileUrlProvider files) {
    this.service = service;
    this.files = files;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('USER_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  UserResponses.Basic create(@Valid @RequestBody CreateUserRequest r) {
    return UserResponses.Basic.from(
        service.create(
            new NewUser(
                r.name(),
                r.email(),
                r.password(),
                Role.valueOf(r.role()),
                r.hospitalId(),
                r.hospitalName(),
                r.address(),
                r.profileFileName(),
                r.profileUrl(),
                r.rateListFileNames())));
  }

  @GetMapping("/dropdown")
  @PreAuthorize("hasAuthority('USER_DROPDOWN_LIST')")
  List<DropdownUser> dropdown(
      @RequestParam(required = false) String search, @RequestParam(required = false) Role role) {
    return service.dropdown(search, role);
  }

  @GetMapping
  @PreAuthorize("hasAuthority('USER_LIST')")
  PagedResult<UserResponses.Row> list(@Valid UserListQuery q) {
    var page =
        service.list(
            new UserFilter(q.name(), q.email(), q.role() == null ? null : Role.valueOf(q.role())),
            q.page());
    return new PagedResult<>(
        page.total(), page.data().stream().map(v -> UserResponses.Row.from(v, urls(v))).toList());
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAuthority('USER_READ')")
  UserResponses.Detail get(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable UUID id) {
    UserView v = service.get(caller, id);
    return UserResponses.Detail.from(v, urls(v));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAuthority('USER_UPDATE')")
  UserResponses.Basic update(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateUserRequest r) {
    return UserResponses.Basic.from(
        service.update(
            caller,
            id,
            new UserChanges(
                r.name(),
                r.role() == null ? null : Role.valueOf(r.role()),
                r.hospitalId(),
                r.hospitalName(),
                r.address(),
                r.profileFileName(),
                r.profileUrl(),
                r.rateListFileNames())));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAuthority('USER_DELETE')")
  UserResponses.Deleted delete(@PathVariable UUID id) {
    return UserResponses.Deleted.from(service.delete(id));
  }

  /** Download links exist only for hospitals (rate lists); empty when no storage is set up. */
  private List<String> urls(UserView v) {
    if (v.role() != Role.HOSPITAL) {
      return List.of();
    }
    return v.rateListFileNames().stream().map(files::downloadUrl).filter(Objects::nonNull).toList();
  }
}
