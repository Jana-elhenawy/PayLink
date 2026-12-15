package com.paylink.audit.listener;

import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.service.AuditService;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentRefundedEvent;
import com.paylink.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Synchronous Observer recording audit entries inside the publisher's active transaction for
 * payment lifecycle outcomes and reconciliation discrepancies (US-25, AC-25.4, AC-25.8).
 */
@Component
public class AuditEventListener {

  static final String SYSTEM_ACTOR = "payment-module";

  private final AuditService auditService;

  public AuditEventListener(AuditService auditService) {
    this.auditService = auditService;
  }

  @EventListener
  public void onPaymentCompleted(PaymentCompletedEvent event) {
    String entityId = resolveEntityId(event.paymentReference(), event.paymentId());
    String reason =
        event.billerCode() != null && !event.billerCode().isBlank()
            ? "Payment completed for biller " + event.billerCode()
            : "Payment completed";
    String afterValue = event.totalAmount() != null ? "total=" + event.totalAmount() : "COMPLETED";
    auditService.record(
        RecordAuditCommand.forSystem(
            SYSTEM_ACTOR,
            "PAYMENT_COMPLETED",
            "PAYMENT",
            entityId,
            reason,
            null,
            null,
            afterValue));
  }

  @EventListener
  public void onPaymentFailed(PaymentFailedEvent event) {
    String entityId = resolveEntityId(event.paymentReference(), event.paymentId());
    String reason = formatFailureReason(event.reasonCode(), event.reasonMessage());
    auditService.record(
        RecordAuditCommand.forSystem(
            SYSTEM_ACTOR, "PAYMENT_FAILED", "PAYMENT", entityId, reason, null, null, "FAILED"));
  }

  @EventListener
  public void onPaymentRefunded(PaymentRefundedEvent event) {
    String entityId = resolveEntityId(event.paymentReference(), event.paymentId());
    String reason =
        event.reason() != null && !event.reason().isBlank()
            ? event.reason().trim()
            : "Payment refunded";
    String afterValue =
        event.refundedAmount() != null ? "refunded=" + event.refundedAmount() : "REFUNDED";
    auditService.record(
        RecordAuditCommand.forSystem(
            SYSTEM_ACTOR, "PAYMENT_REFUNDED", "PAYMENT", entityId, reason, null, null, afterValue));
  }

  @EventListener
  public void onReconciliationDiscrepancy(ReconciliationDiscrepancyDetectedEvent event) {
    String entityId = resolveEntityId(event.paymentReference(), event.runId());
    String reason =
        String.format(
            "Reconciliation discrepancy %s (%s) for biller %s on %s",
            event.type(), event.severity(), event.billerCode(), event.settlementDate());
    String beforeValue = event.paylinkAmount() != null ? "paylink=" + event.paylinkAmount() : null;
    String afterValue = event.billerAmount() != null ? "biller=" + event.billerAmount() : null;
    auditService.record(
        RecordAuditCommand.forSystem(
            SYSTEM_ACTOR,
            "RECONCILIATION_DISCREPANCY_DETECTED",
            "RECONCILIATION_DISCREPANCY",
            entityId,
            reason,
            null,
            beforeValue,
            afterValue));
  }

  private static String resolveEntityId(String reference, Integer fallbackId) {
    if (reference != null && !reference.isBlank()) {
      return reference.trim();
    }
    return fallbackId != null ? String.valueOf(fallbackId) : "UNKNOWN";
  }

  private static String formatFailureReason(String code, String message) {
    boolean hasCode = code != null && !code.isBlank();
    boolean hasMsg = message != null && !message.isBlank();
    if (hasCode && hasMsg) {
      return code.trim() + ": " + message.trim();
    }
    if (hasMsg) {
      return message.trim();
    }
    if (hasCode) {
      return code.trim();
    }
    return "Payment failed";
  }
}
