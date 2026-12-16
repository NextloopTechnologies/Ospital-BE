package com.nextloop.ospital.platform.persistence;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Base for entities whose id is created in code (UUID v4). Without {@link Persistable} Spring Data
 * treats any entity with an id as existing and runs a SELECT before every INSERT. Every module's
 * entities extend this so a create costs one statement.
 */
@MappedSuperclass
public abstract class BaseEntity implements Persistable<UUID> {
  @Id private UUID id;

  @Transient private boolean isNew = true;

  protected BaseEntity() {
    this(UUID.randomUUID());
  }

  /** For rows whose id is decided elsewhere (a hospital shares the id of its login). */
  protected BaseEntity(UUID id) {
    this.id = id;
  }

  @Override
  public UUID getId() {
    return id;
  }

  @Override
  public boolean isNew() {
    return isNew;
  }

  @PostLoad
  @PostPersist
  void markNotNew() {
    this.isNew = false;
  }
}
