package com.nextloop.ospital.comms.internal.web;

import com.nextloop.ospital.comms.internal.persistence.Comment;
import com.nextloop.ospital.comms.internal.persistence.CommentType;
import com.nextloop.ospital.comms.internal.service.CommentService;
import com.nextloop.ospital.comms.internal.service.CommentService.CommentFilter;
import com.nextloop.ospital.comms.internal.service.CommentService.CommentRow;
import com.nextloop.ospital.comms.internal.service.CommentService.NewComment;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/comments")
class CommentController {
  private final CommentService service;

  CommentController(CommentService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('COMMENT_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> create(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @Valid @RequestBody CommentRequests.Create r) {
    Comment c =
        service.create(
            caller,
            new NewComment(
                r.text(),
                CommentType.valueOf(r.type()),
                r.insuranceRequestId(),
                r.hospitalId(),
                r.fileUrl()));
    return json(c);
  }

  /** A bare array, newest first. */
  @GetMapping
  @PreAuthorize("hasAuthority('COMMENT_LIST')")
  List<Map<String, Object>> list(
      @AuthenticationPrincipal AuthenticatedUser caller, @Valid CommentRequests.ListQuery q) {
    List<CommentRow> rows =
        service.list(
            caller,
            new CommentFilter(
                q.type(),
                q.insuranceRequestId(),
                q.createdBy(),
                q.hospitalId(),
                q.cursor(),
                q.take()));
    return rows.stream()
        .map(
            r -> {
              Map<String, Object> m = json(r.comment());
              Map<String, Object> creator = null;
              if (r.creator() != null) {
                creator = new LinkedHashMap<>();
                creator.put("id", r.creator().id());
                creator.put("name", r.creator().name());
                creator.put("profileUrl", r.creator().profileUrl());
                creator.put("role", r.creator().role());
              }
              m.put("creator", creator);
              return m;
            })
        .toList();
  }

  @PatchMapping("/markRead/{hospitalId}")
  @PreAuthorize("hasAuthority('COMMENT_MARK_READ')")
  Map<String, Integer> markRead(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable String hospitalId) {
    return Map.of("count", service.markHospitalRead(caller, hospitalId));
  }

  @GetMapping("/manager_chats_unReadCount")
  @PreAuthorize("hasAuthority('COMMENT_MANAGER_CHAT_UNREAD_COUNT')")
  Map<String, Long> managerChatsUnreadCount(@AuthenticationPrincipal AuthenticatedUser caller) {
    return Map.of("count", service.managerChatUnread(caller));
  }

  @GetMapping("/list_manager_comments")
  @PreAuthorize("hasAuthority('COMMENT_MANAGER_LIST')")
  List<Map<String, Object>> managerChats() {
    return service.managerChats();
  }

  /** Needs its own permission (decision Q6): the PoC left this route open to every user. */
  @PatchMapping("/mark_read")
  @PreAuthorize("hasAuthority('COMMENT_MARK_CLAIM_READ')")
  Map<String, Integer> markClaimRead(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestBody(required = false) CommentRequests.MarkClaimRead r) {
    return Map.of(
        "updatedCount", service.markClaimRead(caller, r == null ? null : r.insuranceRequestId()));
  }

  private static Map<String, Object> json(Comment c) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", c.getId());
    m.put("text", c.getText());
    m.put("type", c.getType());
    m.put("insuranceRequestId", c.getClaimId());
    m.put("hospitalId", c.getHospitalId());
    m.put("fileUrl", c.getFileUrl());
    m.put("isRead", c.isRead());
    m.put("createdBy", c.getCreatedBy());
    m.put("createdAt", c.getCreatedAt());
    return m;
  }
}
