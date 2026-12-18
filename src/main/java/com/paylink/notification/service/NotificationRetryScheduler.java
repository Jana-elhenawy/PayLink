package com.paylink.notification.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodic poller that retries due {@code PENDING} notifications from the database (AC-23.5). */
@Component
@ConditionalOnProperty(
    name = "paylink.notifications.scheduling-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class NotificationRetryScheduler {

  private final NotificationService notificationService;

  public NotificationRetryScheduler(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @Scheduled(fixedDelayString = "${paylink.notifications.poll-interval-ms:5000}")
  public void pollAndRetry() {
    notificationService.retryPendingNotifications();
  }
}
