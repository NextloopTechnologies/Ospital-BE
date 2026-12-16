package com.nextloop.ospital.comms.internal.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentRepository
    extends JpaRepository<Comment, UUID>, JpaSpecificationExecutor<Comment> {
  /** Marks the unread comments of a hospital that somebody else wrote as read. */
  @Modifying
  @Query(
      "update Comment c set c.read = true where c.hospitalId = :hospitalId and c.read = false"
          + " and (c.createdBy is null or c.createdBy <> :userId)")
  int markHospitalCommentsRead(@Param("hospitalId") UUID hospitalId, @Param("userId") UUID userId);

  /** Unread comments of a claim written by somebody else (the caller picks whose by id). */
  @Query(
      "select c from Comment c where c.claimId = :claimId and c.read = false"
          + " and (c.createdBy is not null and c.createdBy <> :userId)")
  List<Comment> unreadOfClaimNotBy(@Param("claimId") UUID claimId, @Param("userId") UUID userId);

  @Modifying
  @Query("update Comment c set c.read = true where c.id in :ids")
  int markRead(@Param("ids") Collection<UUID> ids);

  long countByTypeAndReadFalseAndCreatedByNot(CommentType type, UUID createdBy);

  long countByTypeAndHospitalIdAndReadFalseAndCreatedByNot(
      CommentType type, UUID hospitalId, UUID createdBy);
}
