package com.nextloop.ospital.comms.internal.service;

import com.nextloop.ospital.claims.ClaimNews;
import com.nextloop.ospital.comms.internal.persistence.Comment;
import com.nextloop.ospital.comms.internal.persistence.CommentRepository;
import com.nextloop.ospital.comms.internal.persistence.CommentType;
import com.nextloop.ospital.comms.internal.persistence.Notification;
import com.nextloop.ospital.comms.internal.persistence.NotificationRepository;
import com.nextloop.ospital.identity.UserDirectory;
import com.nextloop.ospital.leads.LeadReceived;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns news from other modules into chat lines and notifications, inside the request that caused
 * it (a failed request leaves nothing behind).
 */
@Component
class NewsRecorder {
  private final CommentRepository comments;
  private final NotificationRepository notifications;
  private final UserDirectory users;

  NewsRecorder(
      CommentRepository comments, NotificationRepository notifications, UserDirectory users) {
    this.comments = comments;
    this.notifications = notifications;
    this.users = users;
  }

  /** A SYSTEM line in the hospital's chat for the claim and/or a notification for one person. */
  @EventListener
  void on(ClaimNews news) {
    if (news.addToChat()) {
      comments.save(
          new Comment(
              news.message(),
              CommentType.SYSTEM,
              news.claimId(),
              news.hospitalId(),
              null,
              true,
              news.actor().id()));
    }
    if (news.notifyUserId() != null) {
      notifications.save(new Notification(news.notifyUserId(), news.message()));
    }
  }

  /** Every admin and super admin is told about a new website enquiry. */
  @EventListener
  void on(LeadReceived lead) {
    String message =
        "New website enquiry: " + lead.name() + " (" + lead.hospital() + ") — " + lead.phone();
    for (var adminId : users.adminIds()) {
      notifications.save(new Notification(adminId, message));
    }
  }
}
