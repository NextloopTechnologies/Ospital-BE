package com.nextloop.ospital.platform.security;

import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Login is required for routes that exist. A route that does not exist is not hidden behind a
 * login: it falls through to a plain 404, as in the PoC where the guard only runs on real routes.
 */
final class UnmatchedRouteAuthorization
    implements AuthorizationManager<RequestAuthorizationContext> {
  private final RequestMappingHandlerMapping mappings;

  UnmatchedRouteAuthorization(RequestMappingHandlerMapping mappings) {
    this.mappings = mappings;
  }

  @Override
  public AuthorizationDecision authorize(
      Supplier<? extends Authentication> authentication, RequestAuthorizationContext context) {
    Authentication auth = authentication.get();
    if (auth != null && auth.isAuthenticated() && !isAnonymous(auth)) {
      return new AuthorizationDecision(true);
    }
    return new AuthorizationDecision(!routeExists(context));
  }

  private boolean routeExists(RequestAuthorizationContext context) {
    try {
      return mappings.getHandler(context.getRequest()) != null;
    } catch (Exception e) {
      // wrong method / media type on a known path: the route exists, so a login is required
      return true;
    }
  }

  private static boolean isAnonymous(Authentication auth) {
    return auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken;
  }
}
