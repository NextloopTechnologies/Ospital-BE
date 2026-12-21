package com.nextloop.ospital.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads {@code Authorization: Bearer <token>} and, when valid, logs the caller in. A bad token does
 * not stop the request here: public routes ignore it (as the PoC's @Public routes do) and every
 * other route answers 401 with the reason stored in {@link #REJECTION}.
 */
public class BearerTokenFilter extends OncePerRequestFilter {
  public static final String REJECTION = BearerTokenFilter.class.getName() + ".rejection";

  private final ObjectProvider<TokenAuthenticator> authenticator;

  public BearerTokenFilter(ObjectProvider<TokenAuthenticator> authenticator) {
    this.authenticator = authenticator;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null && header.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
      String token = header.substring(7).trim();
      TokenAuthenticator tokens = authenticator.getIfAvailable();
      try {
        if (tokens == null) {
          throw new TokenRejectedException("Unauthorized");
        }
        AuthenticatedUser user = tokens.authenticate(token);
        var authorities =
            user.permissions().stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        SecurityContextHolder.getContext()
            .setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
      } catch (TokenRejectedException e) {
        request.setAttribute(REJECTION, e.getMessage());
      }
    }
    chain.doFilter(request, response);
  }
}
