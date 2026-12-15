package com.paylink.notification.provider;

import com.paylink.notification.port.PaymentNotificationContextPort;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Default no-op {@link PaymentNotificationContextPort} used when the payment module is not present
 * on the branch.
 */
@Component
@ConditionalOnMissingBean(PaymentNotificationContextPort.class)
public class UnavailablePaymentNotificationContextAdapter
    implements PaymentNotificationContextPort {

  @Override
  public Optional<PaymentNotificationContext> findByPaymentId(Integer paymentId) {
    return Optional.empty();
  }
}
