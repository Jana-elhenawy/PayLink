package com.paylink.notification.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.audit.listener.AuditEventListener;
import com.paylink.audit.model.AuditLog;
import com.paylink.audit.repository.AuditLogRepository;
import com.paylink.audit.service.AuditService;
import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.dto.SendNotificationRequest;
import com.paylink.notification.exception.NotificationDeliveryException;
import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.port.PaymentNotificationContextPort.PaymentNotificationContext;
import com.paylink.notification.port.PushProvider;
import com.paylink.notification.port.SmsProvider;
import com.paylink.notification.provider.PushNotificationStrategy;
import com.paylink.notification.provider.SmsNotificationStrategy;
import com.paylink.notification.repository.NotificationAttemptRepository;
import com.paylink.notification.repository.NotificationRepository;
import com.paylink.notification.service.NotificationService;
import com.paylink.notification.template.NotificationTemplates;
import com.paylink.payment.event.PaymentCompletedEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Verifies end-to-end event wiring between {@link AuditEventListener}, {@link
 * NotificationEventListener}, {@link AuditService}, and {@link NotificationService} without Docker.
 */
class EventWiringTest {

  @Test
  void duplicateEventIsIgnoredAndNotificationFailureDoesNotRollbackAudit() {
    AuditLogRepository auditRepo = mock(AuditLogRepository.class);
    when(auditRepo.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));
    AuditService auditService = new AuditService(auditRepo);
    AuditEventListener auditListener = new AuditEventListener(auditService);

    NotificationRepository notificationRepo = mock(NotificationRepository.class);
    NotificationAttemptRepository attemptRepo = mock(NotificationAttemptRepository.class);
    SmsProvider smsProvider = mock(SmsProvider.class);
    PushProvider pushProvider = mock(PushProvider.class);
    doThrow(new NotificationDeliveryException("SMS down")).when(smsProvider).sendSms(any(), any());

    AtomicInteger idSeq = new AtomicInteger(1);
    AtomicBoolean smsCreated = new AtomicBoolean(false);
    AtomicBoolean pushCreated = new AtomicBoolean(false);
    when(notificationRepo.existsByPaymentReferenceAndChannelAndTemplateCode(
            eq("PAY-700"), eq(NotificationChannel.SMS), eq("PAYMENT_COMPLETED")))
        .thenAnswer(inv -> smsCreated.get());
    when(notificationRepo.existsByPaymentReferenceAndChannelAndTemplateCode(
            eq("PAY-700"), eq(NotificationChannel.PUSH), eq("PAYMENT_COMPLETED")))
        .thenAnswer(inv -> pushCreated.get());
    when(notificationRepo.save(any(Notification.class)))
        .thenAnswer(
            inv -> {
              Notification n = inv.getArgument(0);
              if (n.getId() == null) {
                var field = Notification.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(n, idSeq.getAndIncrement());
              }
              if (n.getChannel() == NotificationChannel.SMS) {
                smsCreated.set(true);
              } else {
                pushCreated.set(true);
              }
              return n;
            });
    when(attemptRepo.save(any(NotificationAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

    NotificationService notificationService =
        new NotificationService(
            notificationRepo,
            attemptRepo,
            List.of(
                new SmsNotificationStrategy(smsProvider),
                new PushNotificationStrategy(pushProvider)),
            new NotificationTemplates(),
            new NotificationProperties(),
            Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
    PaymentNotificationContextPort contextPort =
        paymentId ->
            Optional.of(
                new PaymentNotificationContext(
                    42, new BigDecimal("100.00"), new BigDecimal("2.50")));
    NotificationEventListener notificationListener =
        new NotificationEventListener(notificationService, contextPort);

    PaymentCompletedEvent event =
        new PaymentCompletedEvent(
            700,
            "PAY-700",
            "ELECTROCO",
            new BigDecimal("102.50"),
            Instant.parse("2026-12-15T12:00:00Z"));

    // 1. Audit runs synchronously in caller tx; notification runs after commit even if SMS fails.
    auditListener.onPaymentCompleted(event);
    notificationListener.onPaymentCompleted(event);

    verify(auditRepo, times(1)).save(any(AuditLog.class));
    verify(smsProvider, times(1)).sendSms(eq(42), any());
    verify(pushProvider, times(1)).sendPush(eq(42), any());

    // 2. Replayed/duplicate event does not send additional notifications.
    List<NotificationResponse> duplicateResult =
        notificationService.send(
            SendNotificationRequest.paymentCompleted(
                event.paymentReference(),
                42,
                event.billerCode(),
                new BigDecimal("100.00"),
                new BigDecimal("2.50"),
                event.totalAmount(),
                event.occurredAt()));
    assertEquals(0, duplicateResult.size());
    verify(smsProvider, times(1)).sendSms(eq(42), any());
    verify(pushProvider, times(1)).sendPush(eq(42), any());
  }
}
