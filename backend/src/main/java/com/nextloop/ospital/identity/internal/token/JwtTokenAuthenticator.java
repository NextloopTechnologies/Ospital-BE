package com.nextloop.ospital.identity.internal.token;

import com.nextloop.ospital.identity.internal.persistence.AppUser;
import com.nextloop.ospital.identity.internal.persistence.AppUserRepository;
import com.nextloop.ospital.identity.internal.service.RolePermissions;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.security.Role;
import com.nextloop.ospital.platform.security.TokenAuthenticator;
import com.nextloop.ospital.platform.security.TokenRejectedException;
import org.springframework.stereotype.Component;

/**
 * Adapter for the platform's token port. The user is read from the database on every request, so a
 * deleted user's token stops working at once and a changed role applies at once (as in the PoC).
 */
@Component
class JwtTokenAuthenticator implements TokenAuthenticator {
  private final JwtTokenService tokens;
  private final AppUserRepository users;

  JwtTokenAuthenticator(JwtTokenService tokens, AppUserRepository users) {
    this.tokens = tokens;
    this.users = users;
  }

  @Override
  public AuthenticatedUser authenticate(String token) {
    AppUser user =
        users
            .findById(tokens.subject(token))
            .orElseThrow(() -> new TokenRejectedException("Unauthorized"));
    return new AuthenticatedUser(
        user.getId(),
        user.getEmail(),
        user.getName(),
        user.getRole(),
        user.getRole() == Role.HOSPITAL_MANAGER ? user.getHospitalId() : null,
        RolePermissions.of(user.getRole()));
  }
}
