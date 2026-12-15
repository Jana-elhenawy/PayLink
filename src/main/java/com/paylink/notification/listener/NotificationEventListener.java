package com.paylink.notification.listener;

import com.paylink.notification.dto.SendNotificationRequest;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.port.PaymentNotificationContextPort.PaymentNotificationContext;
import com.paylink.notification.service.NotificationService;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentRefundedEvent;
import java.math.BigDecimal;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Observer reacting strictly after transaction commit ({@link TransactionPhase#AFTER_COMMIT}) to
 * trigger customer notifications (US-22, AC-22.3, AC-22.4, AC-22.5).
 *
 * <p>Resolves customer and amount breakdown metadata through {@link PaymentNotificationContextPort}
 * without modifying Mazen's payment event contracts. Duplicate/replayed events are deduplicated in
 * {@link NotificationService} and by the database unique constraint on {@code (payment_reference,
 * channel, template_code)}.
 */
@Component
public class NotificationEventListener {

  private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

  private final NotificationService notificationService;
  private final PaymentNotificationContextPort paymentContextPort;

  public NotificationEventListener(
      NotificationService notificationService, PaymentNotificationContextPort paymentContextPort) {
    this.notificationService = notificationService;
    this.paymentContextPort = paymentContextPort;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onPaymentCompleted(PaymentCompletedEvent event) {
    if (event == null || event.paymentId() == null) {
      return;
    }
    Optional<PaymentNotificationContext> contextOpt =
        paymentContextPort.findByPaymentId(event.paymentId());
    if (contextOpt.isEmpty() || !hasValidUserId(contextOpt.get())) {
      log.warn(
          "Skipping completion notification; payment context unavailable for paymentId={}, paymentReference={}",
          event.paymentId(),
          event.paymentReference());
      return;
    }
    PaymentNotificationContext context = contextOpt.get();
    BigDecimal billAmount =
        context.billAmount() != null ? context.billAmount() : event.totalAmount();
    BigDecimal feeAmount = context.feeAmount() != null ? context.feeAmount() : BigDecimal.ZERO;

    sendSafely(
        SendNotificationRequest.paymentCompleted(
            event.paymentReference(),
            context.userId(),
            event.billerCode(),
            billAmount,
            feeAmount,
            event.totalAmount(),
            event.occurredAt()));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onPaymentFailed(PaymentFailedEvent event) {
    if (event == null || event.paymentId() == null) {
      return;
    }
    Optional<PaymentNotificationContext> contextOpt =
        paymentContextPort.findByPaymentId(event.paymentId());
    if (contextOpt.isEmpty() || !hasValidUserId(contextOpt.get())) {
      log.warn(
          "Skipping failure notification; payment context unavailable for paymentId={}, paymentReference={}",
          event.paymentId(),
          event.paymentReference());
      return;
    }
    String reason =
        firstNonBlank(event.reasonMessage(), event.reasonCode(), "Payment failed at biller");
    sendSafely(
        SendNotificationRequest.paymentFailed(
            event.paymentReference(), contextOpt.get().userId(), reason));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onPaymentRefunded(PaymentRefundedEvent event) {
    if (event == null || event.paymentId() == null) {
      return;
    }
    Optional<PaymentNotificationContext> contextOpt =
        paymentContextPort.findByPaymentId(event.paymentId());
    if (contextOpt.isEmpty() || !hasValidUserId(contextOpt.get())) {
      log.warn(
          "Skipping refund notification; payment context unavailable for paymentId={}, paymentReference={}",
          event.paymentId(),
          event.paymentReference());
      return;
    }
    String reason = firstNonBlank(event.reason(), "Refund processed to wallet", null);
    sendSafely(
        SendNotificationRequest.paymentRefunded(
            event.paymentReference(), contextOpt.get().userId(), event.refundedAmount(), reason));
  }

  private void sendSafely(SendNotificationRequest request) {
    try {
      notificationService.send(request);
    } catch (RuntimeException ex) {
      log.error(
          "Notification dispatch failed for paymentReference={}, template={}",
          request.paymentReference(),
          request.templateCode(),
          ex);
    }
  }

  private static boolean hasValidUserId(PaymentNotificationContext context) {
    return context.userId() != null && context.userId() > 0;
  }

  private static String firstNonBlank(String primary, String secondary, String fallback) {
    if (primary != null && !primary.isBlank()) {
      return primary.trim();
    }
    if (secondary != null && !secondary.isBlank()) {
      return secondary.trim();
    }
    return fallback;
  }
}
