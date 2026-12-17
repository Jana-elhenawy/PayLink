package com.paylink.notification.provider;

import com.paylink.notification.port.PaymentNotificationContextPort;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default no-op {@link PaymentNotificationContextPort} used when the payment module is not present
 * on the branch. Registered via {@link com.paylink.notification.config.NotificationConfig}.
 */
public class UnavailablePaymentNotificationContextAdapter
    implements PaymentNotificationContextPort {

  private static final Logger log =
      LoggerFactory.getLogger(UnavailablePaymentNotificationContextAdapter.class);

  @Override
  public Optional<PaymentNotificationContext> findByPaymentId(Integer paymentId) {
    log.warn(
        "PaymentNotificationContextPort fallback active; payment module adapter is not wired for paymentId={}",
        paymentId);
    return Optional.empty();
  }
}
