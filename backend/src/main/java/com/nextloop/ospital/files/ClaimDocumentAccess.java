package com.nextloop.ospital.files;

import java.util.Optional;
import java.util.UUID;

/**
 * Port the claims module implements: may this caller download that stored file as a claim document?
 */
public interface ClaimDocumentAccess {
  /**
   * True when {@code key} is a document of a claim in the caller's hospital ({@code hospitalScope}
   * present) or of any claim (empty, for admins).
   */
  boolean canDownload(String key, Optional<UUID> hospitalScope);
}
