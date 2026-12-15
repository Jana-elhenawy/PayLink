package com.paylink.notification.provider;

import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.exception.NotificationDeliveryException;
import com.paylink.notification.port.PushProvider;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Stub {@link PushProvider} with a configurable {@code failAlways} switch. */
@Component
public class StubPushProvider implements PushProvider {

  private static final Logger log = LoggerFactory.getLogger(StubPushProvider.class);

  private final AtomicBoolean failAlways;

  public StubPushProvider(NotificationProperties properties) {
    this.failAlways = new AtomicBoolean(properties.getPush().isFailAlways());
  }

  public void setFailAlways(boolean failAlways) {
    this.failAlways.set(failAlways);
  }

  public boolean isFailAlways() {
    return failAlways.get();
  }

  @Override
  public void sendPush(Integer userId, String message) {
    if (failAlways.get()) {
      throw new NotificationDeliveryException("Push provider unavailable (simulated outage)");
    }
    log.info("Stub Push delivered to userId={}", userId);
  }
}
