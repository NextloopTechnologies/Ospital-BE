package com.nextloop.ospital.identity.internal.web;

import com.nextloop.ospital.identity.internal.service.AuthService;
import com.nextloop.ospital.identity.internal.service.AuthService.LoginResult;
import com.nextloop.ospital.platform.security.Role;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
class AuthController {
  private final AuthService service;

  AuthController(AuthService service) {
    this.service = service;
  }

  /** Public. Answers 201 like the PoC. */
  @PostMapping("/login")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> login(@Valid @RequestBody LoginRequest request) {
    LoginResult r = service.login(request.email(), request.password());
    Map<String, Object> user = new LinkedHashMap<>();
    user.put("id", r.id());
    user.put("name", r.name());
    user.put("email", r.email());
    user.put("role", r.role());
    user.put("hospitalId", r.hospitalId());
    return Map.of("user", user, "access_token", r.accessToken());
  }

  /** Creates a login and returns a token for the new user (the frontend does not call this). */
  @PostMapping("/register")
  @PreAuthorize("hasAuthority('USER_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> register(@Valid @RequestBody RegisterRequest request) {
    LoginResult r =
        service.register(
            request.email(), request.password(), request.name(), Role.valueOf(request.role()));
    Map<String, Object> user = new LinkedHashMap<>();
    user.put("id", r.id());
    user.put("name", r.name());
    user.put("email", r.email());
    user.put("role", r.role());
    return Map.of("user", user, "access_token", r.accessToken());
  }
}
