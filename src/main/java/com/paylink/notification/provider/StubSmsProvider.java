package com.paylink.notification.provider;

import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.exception.NotificationDeliveryException;
import com.paylink.notification.port.SmsProvider;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stub {@link SmsProvider} with a configurable {@code failAlways} switch for HC-5 failure testing.
 */
@Component
public class StubSmsProvider implements SmsProvider {

  private static final Logger log = LoggerFactory.getLogger(StubSmsProvider.class);

  private final AtomicBoolean failAlways;

  public StubSmsProvider(NotificationProperties properties) {
    this.failAlways = new AtomicBoolean(properties.getSms().isFailAlways());
  }

  public void setFailAlways(boolean failAlways) {
    this.failAlways.set(failAlways);
  }

  public boolean isFailAlways() {
    return failAlways.get();
  }

  @Override
  public void sendSms(Integer userId, String message) {
    if (failAlways.get()) {
      throw new NotificationDeliveryException("SMS provider unavailable (simulated HC-5 outage)");
    }
    log.info("Stub SMS delivered to userId={}", userId);
  }
}
