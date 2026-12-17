package com.paylink.notification.dto;

import com.paylink.notification.model.NotificationTemplateCode;
import java.math.BigDecimal;
import java.time.Instant;

/** Command payload to send a payment lifecycle notification across all customer channels. */
public record SendNotificationRequest(
    String paymentReference,
    Integer userId,
    NotificationTemplateCode templateCode,
    String biller,
    BigDecimal amount,
    BigDecimal fee,
    BigDecimal total,
    Instant occurredAt,
    String failureReason) {

  public static SendNotificationRequest paymentCompleted(
      String paymentReference,
      Integer userId,
      String biller,
      BigDecimal amount,
      BigDecimal fee,
      BigDecimal total,
      Instant occurredAt) {
    return new SendNotificationRequest(
        paymentReference,
        userId,
        NotificationTemplateCode.PAYMENT_COMPLETED,
        biller,
        amount,
        fee,
        total,
        occurredAt,
        null);
  }

  public static SendNotificationRequest paymentFailed(
      String paymentReference, Integer userId, String failureReason) {
    return new SendNotificationRequest(
        paymentReference,
        userId,
        NotificationTemplateCode.PAYMENT_FAILED,
        null,
        null,
        null,
        null,
        null,
        failureReason);
  }

  public static SendNotificationRequest paymentRefunded(
      String paymentReference, Integer userId, BigDecimal refundedAmount, String reason) {
    return new SendNotificationRequest(
        paymentReference,
        userId,
        NotificationTemplateCode.PAYMENT_REFUNDED,
        null,
        refundedAmount,
        null,
        null,
        null,
        reason);
  }
}
