package com.paylink.notification.port;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Local port for resolving customer and fee breakdown metadata for payment lifecycle events.
 *
 * <p>Mazen's payment events carry {@code paymentId} and {@code totalAmount} without {@code userId},
 * {@code billAmount}, or {@code feeAmount}. Once the payment module is merged, it can provide an
 * adapter for this port without modifying payment event records.
 */
public interface PaymentNotificationContextPort {

  Optional<PaymentNotificationContext> findByPaymentId(Integer paymentId);

  record PaymentNotificationContext(Integer userId, BigDecimal billAmount, BigDecimal feeAmount) {}
}
