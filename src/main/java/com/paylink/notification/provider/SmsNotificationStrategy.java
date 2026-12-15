package com.paylink.notification.provider;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.port.NotificationChannelStrategy;
import com.paylink.notification.port.SmsProvider;
import org.springframework.stereotype.Component;

/** Channel strategy routing {@link NotificationChannel#SMS} deliveries to {@link SmsProvider}. */
@Component
public class SmsNotificationStrategy implements NotificationChannelStrategy {

  private final SmsProvider smsProvider;

  public SmsNotificationStrategy(SmsProvider smsProvider) {
    this.smsProvider = smsProvider;
  }

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.SMS;
  }

  @Override
  public void deliver(Notification notification) {
    smsProvider.sendSms(notification.getUserId(), notification.getBody());
  }
}
