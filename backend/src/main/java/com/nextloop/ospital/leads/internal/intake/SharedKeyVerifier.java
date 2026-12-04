package com.nextloop.ospital.leads.internal.intake;

import com.nextloop.ospital.platform.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.stereotype.Component;

/** Adapter: one shared secret, compared in constant time (as the PoC's LeadsKeyGuard did). */
@Component
class SharedKeyVerifier implements LeadIntakeKeyVerifier {
  private final byte[] expected;

  SharedKeyVerifier(LeadsProperties props) {
    this.expected =
        props.apiKey() == null || props.apiKey().isBlank() ? null : digest(props.apiKey());
  }

  @Override
  public void verify(String providedKey) {
    if (expected == null) {
      throw ApiException.unavailable("Lead intake is not configured");
    }
    if (providedKey == null || !MessageDigest.isEqual(digest(providedKey), expected)) {
      throw ApiException.unauthorized("Invalid leads key");
    }
  }

  private static byte[] digest(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
