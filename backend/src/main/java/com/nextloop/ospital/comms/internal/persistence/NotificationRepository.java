package com.nextloop.ospital.comms.internal.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
  List<Notification> findByUserId(UUID userId, Sort sort);

  List<Notification> findByUserIdAndRead(UUID userId, boolean read, Sort sort);

  long countByUserIdAndReadFalse(UUID userId);

  @Modifying
  @Query("update Notification n set n.read = true where n.userId = :userId and n.read = false")
  int markAllRead(@Param("userId") UUID userId);

  @Modifying
  @Query(
      "update Notification n set n.read = true where n.userId = :userId and n.read = false and n.id in :ids")
  int markRead(@Param("userId") UUID userId, @Param("ids") Collection<UUID> ids);
}
