package com.paylink.notification.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

class NotificationRetrySchedulerTest {

  @Test
  void pollAndRetryDelegatesToNotificationService() {
    NotificationService notificationService = mock(NotificationService.class);
    NotificationRetryScheduler scheduler = new NotificationRetryScheduler(notificationService);

    scheduler.pollAndRetry();

    verify(notificationService).retryPendingNotifications();
  }
}
