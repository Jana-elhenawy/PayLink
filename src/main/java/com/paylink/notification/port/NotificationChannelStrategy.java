package com.paylink.notification.port;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;

/** Strategy interface for delivering a notification over a specific channel. */
public interface NotificationChannelStrategy {

  NotificationChannel channel();

  void deliver(Notification notification);
}
