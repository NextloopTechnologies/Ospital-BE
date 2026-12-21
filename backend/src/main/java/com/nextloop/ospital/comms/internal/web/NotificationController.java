package com.nextloop.ospital.comms.internal.web;

import com.nextloop.ospital.comms.internal.persistence.Notification;
import com.nextloop.ospital.comms.internal.service.NotificationService;
import com.nextloop.ospital.comms.internal.service.NotificationService.NotificationList;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/notifications")
class NotificationController {
  private final NotificationService service;

  NotificationController(NotificationService service) {
    this.service = service;
  }

  /**
   * Paging parameters are accepted and ignored: every row comes back; {@code total} is the unread
   * count.
   */
  record ListQuery(
      String isRead,
      @Pattern(
              regexp = "createdAt|message|isRead",
              message = "sortBy must be one of the following values: createdAt, message, isRead")
          String sortBy,
      @Pattern(
              regexp = "asc|desc",
              message = "sortOrder must be one of the following values: asc, desc")
          String sortOrder,
      Integer skip,
      Integer take) {}

  record MarkRead(Boolean markAllRead, List<String> batchRead) {}

  @GetMapping
  @PreAuthorize("hasAuthority('NOTIFICATION_READ_LIST')")
  Map<String, Object> list(@AuthenticationPrincipal AuthenticatedUser caller, @Valid ListQuery q) {
    NotificationList page = service.list(caller, q.isRead(), q.sortBy(), q.sortOrder());
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("total", page.total());
    m.put("data", page.data().stream().map(NotificationController::json).toList());
    return m;
  }

  @PatchMapping
  @PreAuthorize("hasAuthority('NOTIFICATION_MARK_READ')")
  Map<String, Integer> markRead(
      @AuthenticationPrincipal AuthenticatedUser caller, @RequestBody MarkRead r) {
    return Map.of("count", service.markRead(caller, r.markAllRead(), r.batchRead()));
  }

  private static Map<String, Object> json(Notification n) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", n.getId());
    m.put("userId", n.getUserId());
    m.put("message", n.getMessage());
    m.put("isRead", n.isRead());
    m.put("createdAt", n.getCreatedAt());
    return m;
  }
}
