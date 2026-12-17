package com.paylink.notification.provider;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.exception.NotificationDeliveryException;
import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StubProvidersTest {

  @Test
  void stubSmsProviderRespectsFailAlwaysConfigAndToggle() {
    NotificationProperties props = new NotificationProperties();
    props.getSms().setFailAlways(true);
    StubSmsProvider smsProvider = new StubSmsProvider(props);
    SmsNotificationStrategy strategy = new SmsNotificationStrategy(smsProvider);

    assertEquals(NotificationChannel.SMS, strategy.channel());
    assertTrue(smsProvider.isFailAlways());

    Notification notification =
        new Notification(
            "PAY-1", 10, NotificationChannel.SMS, "PAYMENT_COMPLETED", "hi", Instant.now());
    assertThrows(NotificationDeliveryException.class, () -> strategy.deliver(notification));

    smsProvider.setFailAlways(false);
    assertFalse(smsProvider.isFailAlways());
    assertDoesNotThrow(() -> strategy.deliver(notification));
  }

  @Test
  void stubPushProviderRespectsFailAlwaysConfigAndToggle() {
    NotificationProperties props = new NotificationProperties();
    StubPushProvider pushProvider = new StubPushProvider(props);
    PushNotificationStrategy strategy = new PushNotificationStrategy(pushProvider);

    assertEquals(NotificationChannel.PUSH, strategy.channel());
    Notification notification =
        new Notification(
            "PAY-1", 10, NotificationChannel.PUSH, "PAYMENT_COMPLETED", "hi", Instant.now());
    assertDoesNotThrow(() -> strategy.deliver(notification));

    pushProvider.setFailAlways(true);
    assertThrows(NotificationDeliveryException.class, () -> strategy.deliver(notification));
  }
}
