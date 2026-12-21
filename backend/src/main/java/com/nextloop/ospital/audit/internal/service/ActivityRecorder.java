package com.nextloop.ospital.audit.internal.service;

import com.nextloop.ospital.audit.internal.persistence.ActivityLog;
import com.nextloop.ospital.audit.internal.persistence.ActivityLogRepository;
import com.nextloop.ospital.claims.ClaimNews;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Writes one activity entry for every line of claim news (the PoC logged each chat line and each
 * notification). Runs in the publisher's transaction, so it is saved or lost with the request.
 */
@Component
class ActivityRecorder {
  private final ActivityLogRepository log;

  ActivityRecorder(ActivityLogRepository log) {
    this.log = log;
  }

  @EventListener
  void on(ClaimNews news) {
    log.save(
        new ActivityLog(
            news.actor().id(), news.message(), news.targetType(), news.targetId().toString()));
  }
}
