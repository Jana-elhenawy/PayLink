package com.paylink.audit.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentRefundedEvent;
import com.paylink.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;

class AuditEventListenerTest {

  private final AuditService auditService = mock(AuditService.class);
  private final AuditEventListener listener = new AuditEventListener(auditService);

  @Test
  void recordsSystemAuditForPaymentCompleted() {
    listener.onPaymentCompleted(
        new PaymentCompletedEvent(
            1, "PAY-601", "ELECTROCO", new BigDecimal("102.50"), Instant.now()));

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals(ActorType.SYSTEM, cmd.actorType());
    assertEquals(AuditEventListener.SYSTEM_ACTOR, cmd.actorName());
    assertEquals("PAYMENT_COMPLETED", cmd.action());
    assertEquals("PAYMENT", cmd.entityType());
    assertEquals("PAY-601", cmd.entityId());
  }

  @Test
  void recordsSystemAuditForPaymentFailed() {
    listener.onPaymentFailed(
        new PaymentFailedEvent(2, "PAY-602", "AQUA_ERR", "Invalid account", Instant.now()));

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals("PAYMENT_FAILED", cmd.action());
    assertEquals("AQUA_ERR: Invalid account", cmd.reason());
  }

  @Test
  void recordsSystemAuditForPaymentRefunded() {
    listener.onPaymentRefunded(
        new PaymentRefundedEvent(
            3, "PAY-603", new BigDecimal("52.50"), "Biller refusal refund", Instant.now()));

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals("PAYMENT_REFUNDED", cmd.action());
    assertEquals("Biller refusal refund", cmd.reason());
    assertEquals("refunded=52.50", cmd.afterValue());
  }

  @Test
  void recordsSystemAuditForReconciliationDiscrepancy() {
    listener.onReconciliationDiscrepancy(
        new ReconciliationDiscrepancyDetectedEvent(
            77,
            "ELECTROCO",
            LocalDate.of(2026, 12, 15),
            "PAY-604",
            DiscrepancyType.PAID_AT_BILLER_FAILED_IN_PAYLINK,
            DiscrepancySeverity.CRITICAL,
            new BigDecimal("102.50"),
            new BigDecimal("0.00"),
            Instant.now()));

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals(ActorType.SYSTEM, cmd.actorType());
    assertEquals("RECONCILIATION_DISCREPANCY_DETECTED", cmd.action());
    assertEquals("RECONCILIATION_DISCREPANCY", cmd.entityType());
    assertEquals("PAY-604", cmd.entityId());
    assertEquals("paylink=0.00", cmd.beforeValue());
    assertEquals("biller=102.50", cmd.afterValue());
  }

  @Test
  void usesSynchronousEventListenerInCallerTransaction() throws NoSuchMethodException {
    var method =
        AuditEventListener.class.getDeclaredMethod(
            "onPaymentCompleted", PaymentCompletedEvent.class);
    assertNotNull(method.getAnnotation(EventListener.class));
    assertNull(method.getAnnotation(TransactionalEventListener.class));
  }
}
