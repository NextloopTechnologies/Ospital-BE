package com.nextloop.ospital.files;

import java.util.Collection;

/** Port the claims module implements: drop the document records of files that were deleted. */
public interface FileRecords {
  void forget(Collection<String> keys);
}
