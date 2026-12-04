package com.nextloop.ospital.leads.internal.intake;

/** Port: decides whether the marketing website may create leads. Replaceable by another adapter. */
public interface LeadIntakeKeyVerifier {
  /**
   * @throws com.nextloop.ospital.platform.ApiException 503 if intake is not configured, 401 if
   *     wrong
   */
  void verify(String providedKey);
}
