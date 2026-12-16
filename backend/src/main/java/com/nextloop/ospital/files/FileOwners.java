package com.nextloop.ospital.files;

import java.util.UUID;

/**
 * Port the modules that keep file names implement (claims, hospitals, identity): does one of my
 * records of this hospital or this user point at the file? Used to decide who may delete it.
 */
public interface FileOwners {
  boolean isReferencedBy(String key, UUID hospitalId, UUID userId);
}
