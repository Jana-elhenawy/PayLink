package com.paylink.payment.notification;

import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.payment.repository.PaymentRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Payment-backed implementation of {@link PaymentNotificationContextPort} providing customer and
 * amount breakdown metadata for notification events after the payment module is merged.
 */
@Component
public class PaymentNotificationContextAdapter implements PaymentNotificationContextPort {

  private final PaymentRepository paymentRepository;

  public PaymentNotificationContextAdapter(PaymentRepository paymentRepository) {
    this.paymentRepository = paymentRepository;
  }

  @Override
  public Optional<PaymentNotificationContext> findByPaymentId(Integer paymentId) {
    if (paymentId == null) {
      return Optional.empty();
    }
    return paymentRepository
        .findById(paymentId)
        .map(
            payment ->
                new PaymentNotificationContext(
                    payment.getUserId(), payment.getBillAmount(), payment.getFeeAmount()));
  }
}
