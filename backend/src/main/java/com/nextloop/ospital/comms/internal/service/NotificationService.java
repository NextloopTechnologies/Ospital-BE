package com.nextloop.ospital.comms.internal.service;

import com.nextloop.ospital.comms.internal.persistence.Notification;
import com.nextloop.ospital.comms.internal.persistence.NotificationRepository;
import com.nextloop.ospital.platform.error.ValidationException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The caller's own notifications (PoC routes 32 and 33). */
@Service
public class NotificationService {
  private static final Pattern UUID_V4 =
      Pattern.compile(
          "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}",
          Pattern.CASE_INSENSITIVE);

  /**
   * {@code total} is the number of unread notifications, not of rows (the frontend relies on it).
   */
  public record NotificationList(long total, List<Notification> data) {}

  private final NotificationRepository notifications;

  NotificationService(NotificationRepository notifications) {
    this.notifications = notifications;
  }

  /**
   * All rows of the caller (paging parameters are ignored, as in the PoC); filter by read state.
   */
  @Transactional(readOnly = true)
  public NotificationList list(
      AuthenticatedUser caller, String isRead, String sortBy, String sortOrder) {
    Boolean read = null;
    if (isRead != null) {
      if (!isRead.equals("true") && !isRead.equals("false")) {
        throw new ValidationException(List.of("isRead must be a boolean string"));
      }
      read = Boolean.valueOf(isRead);
    }
    Sort.Direction direction = "asc".equals(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
    Sort sort =
        Sort.by(direction, sortBy == null ? "createdAt" : sortBy).and(Sort.by(direction, "id"));
    List<Notification> rows =
        read == null
            ? notifications.findByUserId(caller.id(), sort)
            : notifications.findByUserIdAndRead(caller.id(), read, sort);
    return new NotificationList(notifications.countByUserIdAndReadFalse(caller.id()), rows);
  }

  /** Marks all unread notifications read, or just the listed ones; returns how many changed. */
  @Transactional
  public int markRead(AuthenticatedUser caller, Boolean markAllRead, List<String> batchRead) {
    if (markAllRead == null) {
      throw new ValidationException(List.of("markAllRead must be a boolean value"));
    }
    if (markAllRead) {
      return notifications.markAllRead(caller.id());
    }
    if (batchRead == null) {
      throw new ValidationException(
          List.of("batchRead should not be empty", "batchRead must be an array"));
    }
    if (batchRead.isEmpty()) {
      throw new ValidationException(List.of("batchRead should not be empty"));
    }
    if (batchRead.stream().anyMatch(id -> id == null || !UUID_V4.matcher(id).matches())) {
      throw new ValidationException(List.of("each value in batchRead must be a UUID"));
    }
    return notifications.markRead(caller.id(), batchRead.stream().map(UUID::fromString).toList());
  }
}
