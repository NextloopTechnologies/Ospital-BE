package com.nextloop.ospital.platform.security;

/** A bearer token that cannot be used; the message is returned in the 401 body. */
public class TokenRejectedException extends RuntimeException {
  public TokenRejectedException(String message) {
    super(message);
  }
}
