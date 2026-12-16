package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.identity.internal.persistence.AppUser;
import com.nextloop.ospital.identity.internal.persistence.AppUserRepository;
import com.nextloop.ospital.identity.internal.token.JwtTokenService;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.security.Role;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  /** Who logged in and the token. {@code hospitalId} is only set for a manager (PoC). */
  public record LoginResult(
      UUID id, String name, String email, Role role, UUID hospitalId, String accessToken) {}

  private final AppUserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenService tokens;
  private final UserService userService;

  AuthService(
      AppUserRepository users,
      PasswordEncoder passwordEncoder,
      JwtTokenService tokens,
      UserService userService) {
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.tokens = tokens;
    this.userService = userService;
  }

  @Transactional(readOnly = true)
  public LoginResult login(String email, String password) {
    AppUser user =
        users
            .findByEmail(email.toLowerCase(Locale.ROOT))
            .filter(u -> passwordEncoder.matches(password, u.getPasswordHash()))
            .orElseThrow(() -> ApiException.unauthorized("Invalid credentials"));
    return result(user);
  }

  /** Creates the user and returns a login for the new user, as the PoC does. */
  @Transactional
  public LoginResult register(String email, String password, String name, Role role) {
    UserView created = userService.register(email, password, name, role);
    return result(users.findById(created.id()).orElseThrow());
  }

  private LoginResult result(AppUser user) {
    return new LoginResult(
        user.getId(),
        user.getName(),
        user.getEmail(),
        user.getRole(),
        user.getRole() == Role.HOSPITAL_MANAGER ? user.getHospitalId() : null,
        tokens.issue(user));
  }
}
