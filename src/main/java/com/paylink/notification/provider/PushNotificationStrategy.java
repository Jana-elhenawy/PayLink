package com.paylink.notification.provider;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.port.NotificationChannelStrategy;
import com.paylink.notification.port.PushProvider;
import org.springframework.stereotype.Component;

/** Channel strategy routing {@link NotificationChannel#PUSH} deliveries to {@link PushProvider}. */
@Component
public class PushNotificationStrategy implements NotificationChannelStrategy {

  private final PushProvider pushProvider;

  public PushNotificationStrategy(PushProvider pushProvider) {
    this.pushProvider = pushProvider;
  }

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.PUSH;
  }

  @Override
  public void deliver(Notification notification) {
    pushProvider.sendPush(notification.getUserId(), notification.getBody());
  }
}
