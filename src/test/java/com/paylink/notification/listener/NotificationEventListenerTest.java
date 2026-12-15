package com.paylink.notification.listener;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.notification.dto.SendNotificationRequest;
import com.paylink.notification.model.NotificationTemplateCode;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.port.PaymentNotificationContextPort.PaymentNotificationContext;
import com.paylink.notification.provider.UnavailablePaymentNotificationContextAdapter;
import com.paylink.notification.service.NotificationService;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentRefundedEvent;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

class NotificationEventListenerTest {

  private final NotificationService notificationService = mock(NotificationService.class);
  private final PaymentNotificationContextPort contextPort =
      mock(PaymentNotificationContextPort.class);
  private final NotificationEventListener listener =
      new NotificationEventListener(notificationService, contextPort);

  @Test
  void onPaymentCompletedDispatchesCompletedNotification() {
    Instant now = Instant.parse("2026-12-15T12:00:00Z");
    when(contextPort.findByPaymentId(10))
        .thenReturn(
            Optional.of(
                new PaymentNotificationContext(
                    42, new BigDecimal("100.00"), new BigDecimal("2.50"))));
    PaymentCompletedEvent event =
        new PaymentCompletedEvent(10, "PAY-501", "ELECTROCO", new BigDecimal("102.50"), now);

    listener.onPaymentCompleted(event);

    ArgumentCaptor<SendNotificationRequest> captor =
        ArgumentCaptor.forClass(SendNotificationRequest.class);
    verify(notificationService).send(captor.capture());
    SendNotificationRequest req = captor.getValue();
    assertEquals("PAY-501", req.paymentReference());
    assertEquals(42, req.userId());
    assertEquals(NotificationTemplateCode.PAYMENT_COMPLETED, req.templateCode());
    assertEquals("ELECTROCO", req.biller());
    assertEquals(new BigDecimal("100.00"), req.amount());
    assertEquals(new BigDecimal("2.50"), req.fee());
    assertEquals(new BigDecimal("102.50"), req.total());
    assertEquals(now, req.occurredAt());
  }

  @Test
  void onPaymentFailedDispatchesFailedNotification() {
    when(contextPort.findByPaymentId(11))
        .thenReturn(Optional.of(new PaymentNotificationContext(42, null, null)));
    PaymentFailedEvent event =
        new PaymentFailedEvent(
            11, "PAY-502", "BILLER_REFUSED", "Invalid meter number", Instant.now());

    listener.onPaymentFailed(event);

    ArgumentCaptor<SendNotificationRequest> captor =
        ArgumentCaptor.forClass(SendNotificationRequest.class);
    verify(notificationService).send(captor.capture());
    assertEquals(NotificationTemplateCode.PAYMENT_FAILED, captor.getValue().templateCode());
    assertEquals("Invalid meter number", captor.getValue().failureReason());
  }

  @Test
  void onPaymentRefundedDispatchesDistinctPaymentRefundedTemplate() {
    when(contextPort.findByPaymentId(12))
        .thenReturn(Optional.of(new PaymentNotificationContext(42, null, null)));
    PaymentRefundedEvent event =
        new PaymentRefundedEvent(
            12,
            "PAY-503",
            new BigDecimal("52.50"),
            "Hold released after biller refusal",
            Instant.now());

    listener.onPaymentRefunded(event);

    ArgumentCaptor<SendNotificationRequest> captor =
        ArgumentCaptor.forClass(SendNotificationRequest.class);
    verify(notificationService).send(captor.capture());
    assertEquals("PAY-503", captor.getValue().paymentReference());
    assertEquals(NotificationTemplateCode.PAYMENT_REFUNDED, captor.getValue().templateCode());
    assertEquals(new BigDecimal("52.50"), captor.getValue().amount());
    assertEquals("Hold released after biller refusal", captor.getValue().failureReason());
  }

  @Test
  void skipsWhenPaymentContextIsUnavailable() {
    PaymentNotificationContextPort unavailable = new UnavailablePaymentNotificationContextAdapter();
    NotificationEventListener fallbackListener =
        new NotificationEventListener(notificationService, unavailable);

    fallbackListener.onPaymentCompleted(
        new PaymentCompletedEvent(1, "PAY-1", "ELECTROCO", BigDecimal.TEN, Instant.now()));
    fallbackListener.onPaymentFailed(
        new PaymentFailedEvent(2, "PAY-2", "ERR", "Failed", Instant.now()));
    fallbackListener.onPaymentRefunded(
        new PaymentRefundedEvent(3, "PAY-3", BigDecimal.TEN, "Refund", Instant.now()));

    verifyNoInteractions(notificationService);
  }

  @Test
  void notificationFailureDoesNotPropagate() {
    when(contextPort.findByPaymentId(11))
        .thenReturn(Optional.of(new PaymentNotificationContext(42, null, null)));
    doThrow(new RuntimeException("Unexpected failure")).when(notificationService).send(any());

    assertDoesNotThrow(
        () ->
            listener.onPaymentFailed(
                new PaymentFailedEvent(11, "PAY-504", "ERR", "Refused", Instant.now())));
  }

  @Test
  void listenerMethodsUseAfterCommitWithoutFallbackExecution() throws NoSuchMethodException {
    assertStrictAfterCommit(
        NotificationEventListener.class.getDeclaredMethod(
            "onPaymentCompleted", PaymentCompletedEvent.class));
    assertStrictAfterCommit(
        NotificationEventListener.class.getDeclaredMethod(
            "onPaymentFailed", PaymentFailedEvent.class));
    assertStrictAfterCommit(
        NotificationEventListener.class.getDeclaredMethod(
            "onPaymentRefunded", PaymentRefundedEvent.class));
  }

  private static void assertStrictAfterCommit(Method method) {
    TransactionalEventListener ann = method.getAnnotation(TransactionalEventListener.class);
    assertNotNull(ann);
    assertEquals(TransactionPhase.AFTER_COMMIT, ann.phase());
    assertFalse(ann.fallbackExecution());
  }
}
