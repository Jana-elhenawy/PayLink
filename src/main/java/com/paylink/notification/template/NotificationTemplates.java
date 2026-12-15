package com.paylink.notification.template;

import com.paylink.notification.exception.InvalidNotificationRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

/**
 * Produces customer notification bodies from fixed templates without credentials (AC-22.1, AC-22.2,
 * AC-22.6).
 */
@Component
public class NotificationTemplates {

  private static final DateTimeFormatter UTC_FORMATTER =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

  public String renderPaymentCompleted(
      String paymentReference,
      String biller,
      BigDecimal amount,
      BigDecimal fee,
      BigDecimal total,
      Instant occurredAt) {
    requireNonBlank(paymentReference, "paymentReference");
    requireNonBlank(biller, "biller");
    requireNonNull(amount, "amount");
    requireNonNull(fee, "fee");
    requireNonNull(total, "total");
    requireNonNull(occurredAt, "occurredAt");

    return String.format(
        "PayLink: Payment %s to %s completed. Amount: %s EGP, Fee: %s EGP, Total: %s EGP at %s.",
        paymentReference.trim(),
        biller.trim(),
        formatMoney(amount),
        formatMoney(fee),
        formatMoney(total),
        UTC_FORMATTER.format(occurredAt));
  }

  public String renderPaymentFailed(String paymentReference, String reason) {
    requireNonBlank(paymentReference, "paymentReference");
    requireNonBlank(reason, "reason");

    return String.format(
        "PayLink: Payment %s failed (%s). Your held money returned to your wallet.",
        paymentReference.trim(), reason.trim());
  }

  public String renderPaymentRefunded(
      String paymentReference, BigDecimal refundedAmount, String reason) {
    requireNonBlank(paymentReference, "paymentReference");
    requireNonNull(refundedAmount, "refundedAmount");
    requireNonBlank(reason, "reason");

    return String.format(
        "PayLink: Refund of %s EGP for payment %s completed (%s).",
        formatMoney(refundedAmount), paymentReference.trim(), reason.trim());
  }

  private static String formatMoney(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  private static void requireNonBlank(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new InvalidNotificationRequestException(field + " is required for notification");
    }
  }

  private static void requireNonNull(Object value, String field) {
    if (value == null) {
      throw new InvalidNotificationRequestException(field + " is required for notification");
    }
  }
}
