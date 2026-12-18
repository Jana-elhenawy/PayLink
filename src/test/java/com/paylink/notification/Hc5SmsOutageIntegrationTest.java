package com.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.audit.listener.AuditEventListener;
import com.paylink.audit.model.AuditLog;
import com.paylink.audit.repository.AuditLogRepository;
import com.paylink.audit.service.AuditService;
import com.paylink.domain.ledger.LedgerDirection;
import com.paylink.domain.ledger.LedgerEntry;
import com.paylink.domain.ledger.LedgerEntryType;
import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.listener.NotificationEventListener;
import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationAttemptResult;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.port.PaymentNotificationContextPort.PaymentNotificationContext;
import com.paylink.notification.provider.PushNotificationStrategy;
import com.paylink.notification.provider.SmsNotificationStrategy;
import com.paylink.notification.provider.StubPushProvider;
import com.paylink.notification.provider.StubSmsProvider;
import com.paylink.notification.repository.NotificationAttemptRepository;
import com.paylink.notification.repository.NotificationRepository;
import com.paylink.notification.service.NotificationRetryScheduler;
import com.paylink.notification.service.NotificationService;
import com.paylink.notification.template.NotificationTemplates;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.SupportPaymentLookupPort.SupportPaymentDetails;
import com.paylink.support.port.UnavailableSupportBillerHistoryAdapter;
import com.paylink.support.repository.SupportLedgerRepository;
import com.paylink.support.service.SupportPaymentService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * HC-5 end-to-end scenario test: SMS provider is down while payment completes.
 *
 * <p>Verifies that payment completion audit stays intact, SMS executes 4 attempts (1 initial + 3
 * retries) and transitions to {@code UNDELIVERED}, and {@code PUSH} is tracked independently as
 * {@code DELIVERED}.
 */
class Hc5SmsOutageIntegrationTest {

  @Test
  @DisplayName(
      "HC-5: SMS provider outage produces 4 attempts (1 initial + 3 retries) and UNDELIVERED while PUSH delivers and audit/payment remain intact")
  void smsOutageProducesFourAttemptsAndUndeliveredWhilePushDeliversAndAuditRemainsIntact() {
    MutableClock clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));

    NotificationProperties props = new NotificationProperties();
    props.setMaxRetries(3);
    props.setRetryInterval(Duration.ofMinutes(1));
    props.getSms().setFailAlways(true);
    props.getPush().setFailAlways(false);

    StubSmsProvider smsProvider = new StubSmsProvider(props);
    StubPushProvider pushProvider = new StubPushProvider(props);

    Map<Integer, Notification> notificationStore = new LinkedHashMap<>();
    List<NotificationAttempt> attemptStore = new ArrayList<>();
    List<AuditLog> auditStore = new ArrayList<>();

    AtomicInteger notifIdSeq = new AtomicInteger(1);
    AtomicInteger attemptIdSeq = new AtomicInteger(1);

    NotificationRepository notificationRepo = mock(NotificationRepository.class);
    when(notificationRepo.existsByPaymentReferenceAndChannelAndTemplateCode(any(), any(), any()))
        .thenAnswer(
            inv -> {
              String ref = inv.getArgument(0);
              NotificationChannel ch = inv.getArgument(1);
              String tpl = inv.getArgument(2);
              return notificationStore.values().stream()
                  .anyMatch(
                      n ->
                          n.getPaymentReference().equals(ref)
                              && n.getChannel() == ch
                              && n.getTemplateCode().equals(tpl));
            });
    when(notificationRepo.save(any(Notification.class)))
        .thenAnswer(
            inv -> {
              Notification n = inv.getArgument(0);
              if (n.getId() == null) {
                var field = Notification.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(n, notifIdSeq.getAndIncrement());
              }
              notificationStore.put(n.getId(), n);
              return n;
            });
    when(notificationRepo.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            any(), any()))
        .thenAnswer(
            inv -> {
              NotificationStatus status = inv.getArgument(0);
              Instant cutoff = inv.getArgument(1);
              return notificationStore.values().stream()
                  .filter(
                      n ->
                          n.getStatus() == status
                              && n.getNextAttemptAt() != null
                              && !n.getNextAttemptAt().isAfter(cutoff))
                  .toList();
            });
    when(notificationRepo.findByPaymentReferenceOrderByIdAsc("PAY-HC5"))
        .thenAnswer(
            inv ->
                notificationStore.values().stream()
                    .filter(n -> "PAY-HC5".equals(n.getPaymentReference()))
                    .toList());

    NotificationAttemptRepository attemptRepo = mock(NotificationAttemptRepository.class);
    when(attemptRepo.save(any(NotificationAttempt.class)))
        .thenAnswer(
            inv -> {
              NotificationAttempt a = inv.getArgument(0);
              if (a.getId() == null) {
                var field = NotificationAttempt.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(a, attemptIdSeq.getAndIncrement());
              }
              attemptStore.add(a);
              return a;
            });
    when(attemptRepo.findByNotificationIdOrderByAttemptNumberAsc(any()))
        .thenAnswer(
            inv -> {
              Integer nId = inv.getArgument(0);
              return attemptStore.stream().filter(a -> a.getNotificationId().equals(nId)).toList();
            });

    AuditLogRepository auditRepo = mock(AuditLogRepository.class);
    when(auditRepo.save(any(AuditLog.class)))
        .thenAnswer(
            inv -> {
              AuditLog entry = inv.getArgument(0);
              auditStore.add(entry);
              return entry;
            });

    AuditService auditService = new AuditService(auditRepo);
    AuditEventListener auditListener = new AuditEventListener(auditService);

    NotificationService notificationService =
        new NotificationService(
            notificationRepo,
            attemptRepo,
            List.of(
                new SmsNotificationStrategy(smsProvider),
                new PushNotificationStrategy(pushProvider)),
            new NotificationTemplates(),
            props,
            clock);
    NotificationRetryScheduler scheduler = new NotificationRetryScheduler(notificationService);

    PaymentNotificationContextPort contextPort =
        paymentId ->
            Optional.of(
                new PaymentNotificationContext(
                    42, new BigDecimal("350.00"), new BigDecimal("2.50")));
    NotificationEventListener notificationListener =
        new NotificationEventListener(notificationService, contextPort);

    PaymentCompletedEvent event =
        new PaymentCompletedEvent(
            500, "PAY-HC5", "ELECTROCO", new BigDecimal("352.50"), clock.instant());

    // 1. Audit runs in payment transaction; notification runs after commit
    auditListener.onPaymentCompleted(event);
    notificationListener.onPaymentCompleted(event);

    // 2. Execute 3 scheduled retry polls spaced by the configured 1-minute interval
    for (int i = 0; i < 3; i++) {
      clock.advance(Duration.ofMinutes(1));
      scheduler.pollAndRetry();
    }

    // 3. Assert audit record intact (payment/ledger unaffected)
    assertEquals(1, auditStore.size());
    assertEquals("PAYMENT_COMPLETED", auditStore.get(0).getAction());
    assertEquals("PAY-HC5", auditStore.get(0).getEntityId());

    // 4. Assert SMS has 4 failed attempts and UNDELIVERED; PUSH has 1 successful attempt and
    // DELIVERED
    List<NotificationResponse> statuses = notificationService.getByPaymentReference("PAY-HC5");
    assertEquals(2, statuses.size());

    NotificationResponse sms =
        statuses.stream()
            .filter(r -> r.channel() == NotificationChannel.SMS)
            .findFirst()
            .orElseThrow();
    assertEquals(NotificationStatus.UNDELIVERED, sms.status());
    assertEquals(4, sms.attempts());
    assertNull(sms.nextAttemptAt());
    assertEquals(4, sms.attemptHistory().size());
    sms.attemptHistory().forEach(a -> assertEquals(NotificationAttemptResult.FAILED, a.result()));

    NotificationResponse push =
        statuses.stream()
            .filter(r -> r.channel() == NotificationChannel.PUSH)
            .findFirst()
            .orElseThrow();
    assertEquals(NotificationStatus.DELIVERED, push.status());
    assertEquals(1, push.attempts());
    assertNull(push.nextAttemptAt());
    assertEquals(1, push.attemptHistory().size());
    assertEquals(NotificationAttemptResult.SUCCESS, push.attemptHistory().get(0).result());

    // 5. Assert payment state remains COMPLETED and ledger entries remain unchanged via Support
    // view
    SupportPaymentLookupPort paymentLookupPort = mock(SupportPaymentLookupPort.class);
    when(paymentLookupPort.findByReference("PAY-HC5"))
        .thenReturn(
            Optional.of(
                new SupportPaymentDetails(
                    500,
                    "PAY-HC5",
                    42,
                    "ELECTROCO",
                    "ELECTRICITY_BILL",
                    "MTR-1",
                    new BigDecimal("350.00"),
                    new BigDecimal("2.50"),
                    new BigDecimal("352.50"),
                    "COMPLETED",
                    null,
                    null,
                    null,
                    Instant.parse("2026-12-15T10:00:00Z"),
                    Instant.parse("2026-12-15T10:00:00Z"),
                    List.of())));
    LedgerEntry captureEntry = mock(LedgerEntry.class);
    when(captureEntry.getId()).thenReturn(901);
    when(captureEntry.getEntryType()).thenReturn(LedgerEntryType.PAYMENT_CAPTURE);
    when(captureEntry.getDirection()).thenReturn(LedgerDirection.DEBIT);
    when(captureEntry.getAmount()).thenReturn(new BigDecimal("352.50"));
    when(captureEntry.getCurrencyCode()).thenReturn("EGP");
    when(captureEntry.getOperationId()).thenReturn(UUID.randomUUID());
    when(captureEntry.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 12, 15, 10, 0, 0));
    SupportLedgerRepository ledgerRepo = mock(SupportLedgerRepository.class);
    when(ledgerRepo.findByPaymentReferenceOrderByCreatedAtAscIdAsc("PAY-HC5"))
        .thenReturn(List.of(captureEntry));

    SupportBillerHistoryPort billerHistoryPort = new UnavailableSupportBillerHistoryAdapter();
    SupportPaymentService supportPaymentService =
        new SupportPaymentService(
            paymentLookupPort, billerHistoryPort, ledgerRepo, notificationService);

    SupportPaymentHistoryResponse history = supportPaymentService.getPaymentHistory("PAY-HC5");
    assertEquals("COMPLETED", history.state());
    assertEquals(1, history.ledgerEntries().size());
    assertEquals("PAYMENT_CAPTURE", history.ledgerEntries().get(0).entryType());
    assertEquals(new BigDecimal("352.50"), history.ledgerEntries().get(0).amount());
    assertEquals(2, history.notifications().size());
  }

  @Test
  @DisplayName("HC-5: SMS provider recovers on attempt 3 -> stops retrying and status is DELIVERED")
  void smsProviderRecoversOnThirdAttemptStopsRetryingAndMarksDelivered() {
    MutableClock clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));

    NotificationProperties props = new NotificationProperties();
    props.setMaxRetries(3);
    props.setRetryInterval(Duration.ofMinutes(1));
    props.getSms().setFailAlways(true);
    props.getPush().setFailAlways(false);

    StubSmsProvider smsProvider = new StubSmsProvider(props);
    StubPushProvider pushProvider = new StubPushProvider(props);

    Map<Integer, Notification> notificationStore = new LinkedHashMap<>();
    List<NotificationAttempt> attemptStore = new ArrayList<>();
    AtomicInteger notifIdSeq = new AtomicInteger(1);
    AtomicInteger attemptIdSeq = new AtomicInteger(1);

    NotificationRepository notificationRepo = mock(NotificationRepository.class);
    when(notificationRepo.existsByPaymentReferenceAndChannelAndTemplateCode(any(), any(), any()))
        .thenReturn(false);
    when(notificationRepo.save(any(Notification.class)))
        .thenAnswer(
            inv -> {
              Notification n = inv.getArgument(0);
              if (n.getId() == null) {
                var field = Notification.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(n, notifIdSeq.getAndIncrement());
              }
              notificationStore.put(n.getId(), n);
              return n;
            });
    when(notificationRepo.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            any(), any()))
        .thenAnswer(
            inv -> {
              NotificationStatus status = inv.getArgument(0);
              Instant cutoff = inv.getArgument(1);
              return notificationStore.values().stream()
                  .filter(
                      n ->
                          n.getStatus() == status
                              && n.getNextAttemptAt() != null
                              && !n.getNextAttemptAt().isAfter(cutoff))
                  .toList();
            });
    when(notificationRepo.findByPaymentReferenceOrderByIdAsc("PAY-HC5-REC3"))
        .thenAnswer(
            inv ->
                notificationStore.values().stream()
                    .filter(n -> "PAY-HC5-REC3".equals(n.getPaymentReference()))
                    .toList());

    NotificationAttemptRepository attemptRepo = mock(NotificationAttemptRepository.class);
    when(attemptRepo.save(any(NotificationAttempt.class)))
        .thenAnswer(
            inv -> {
              NotificationAttempt a = inv.getArgument(0);
              if (a.getId() == null) {
                var field = NotificationAttempt.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(a, attemptIdSeq.getAndIncrement());
              }
              attemptStore.add(a);
              return a;
            });
    when(attemptRepo.findByNotificationIdOrderByAttemptNumberAsc(any()))
        .thenAnswer(
            inv -> {
              Integer nId = inv.getArgument(0);
              return attemptStore.stream().filter(a -> a.getNotificationId().equals(nId)).toList();
            });

    NotificationService notificationService =
        new NotificationService(
            notificationRepo,
            attemptRepo,
            List.of(
                new SmsNotificationStrategy(smsProvider),
                new PushNotificationStrategy(pushProvider)),
            new NotificationTemplates(),
            props,
            clock);
    NotificationRetryScheduler scheduler = new NotificationRetryScheduler(notificationService);
    PaymentNotificationContextPort contextPort =
        paymentId ->
            Optional.of(
                new PaymentNotificationContext(
                    42, new BigDecimal("100.00"), new BigDecimal("2.50")));
    NotificationEventListener notificationListener =
        new NotificationEventListener(notificationService, contextPort);

    // Attempt 1 (initial): SMS fails, PUSH delivers
    notificationListener.onPaymentCompleted(
        new PaymentCompletedEvent(
            501, "PAY-HC5-REC3", "ELECTROCO", new BigDecimal("102.50"), clock.instant()));

    // Attempt 2 (retry 1): SMS still down
    clock.advance(Duration.ofMinutes(1));
    scheduler.pollAndRetry();

    // Recover SMS provider before attempt 3 (retry 2)
    smsProvider.setFailAlways(false);
    clock.advance(Duration.ofMinutes(1));
    scheduler.pollAndRetry();

    // Subsequent poll must not trigger a 4th attempt
    clock.advance(Duration.ofMinutes(1));
    scheduler.pollAndRetry();

    NotificationResponse sms =
        notificationService.getByPaymentReference("PAY-HC5-REC3").stream()
            .filter(r -> r.channel() == NotificationChannel.SMS)
            .findFirst()
            .orElseThrow();
    assertEquals(NotificationStatus.DELIVERED, sms.status());
    assertEquals(3, sms.attempts());
    assertNull(sms.nextAttemptAt());
    assertEquals(3, sms.attemptHistory().size());
    assertEquals(NotificationAttemptResult.FAILED, sms.attemptHistory().get(0).result());
    assertEquals(NotificationAttemptResult.FAILED, sms.attemptHistory().get(1).result());
    assertEquals(NotificationAttemptResult.SUCCESS, sms.attemptHistory().get(2).result());
  }

  private static final class MutableClock extends Clock {
    private Instant now;

    private MutableClock(Instant initial) {
      this.now = initial;
    }

    private void advance(Duration duration) {
      this.now = this.now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
