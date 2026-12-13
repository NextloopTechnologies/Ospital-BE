package com.nextloop.ospital.platform.security;

/** Port: turns a bearer token into the logged-in user. The identity module provides it. */
public interface TokenAuthenticator {
  /**
   * @throws TokenRejectedException with the message to show the caller
   */
  AuthenticatedUser authenticate(String token);
}
