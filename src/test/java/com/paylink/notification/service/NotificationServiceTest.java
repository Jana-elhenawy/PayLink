package com.paylink.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.dto.SendNotificationRequest;
import com.paylink.notification.exception.InvalidNotificationRequestException;
import com.paylink.notification.exception.NotificationDeliveryException;
import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationAttemptResult;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import com.paylink.notification.port.PushProvider;
import com.paylink.notification.port.SmsProvider;
import com.paylink.notification.provider.PushNotificationStrategy;
import com.paylink.notification.provider.SmsNotificationStrategy;
import com.paylink.notification.repository.NotificationAttemptRepository;
import com.paylink.notification.repository.NotificationRepository;
import com.paylink.notification.template.NotificationTemplates;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class NotificationServiceTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-15T10:00:00Z");

  private NotificationRepository notificationRepository;
  private NotificationAttemptRepository attemptRepository;
  private SmsProvider smsProvider;
  private PushProvider pushProvider;
  private NotificationProperties properties;
  private NotificationService service;

  @BeforeEach
  void setUp() {
    notificationRepository = mock(NotificationRepository.class);
    attemptRepository = mock(NotificationAttemptRepository.class);
    smsProvider = mock(SmsProvider.class);
    pushProvider = mock(PushProvider.class);

    properties = new NotificationProperties();
    properties.setMaxRetries(3);
    properties.setRetryInterval(Duration.ofSeconds(45));

    Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    service =
        new NotificationService(
            notificationRepository,
            attemptRepository,
            List.of(
                new SmsNotificationStrategy(smsProvider),
                new PushNotificationStrategy(pushProvider)),
            new NotificationTemplates(),
            properties,
            fixedClock);

    AtomicInteger idSeq = new AtomicInteger(1);
    when(notificationRepository.save(any(Notification.class)))
        .thenAnswer(
            inv -> {
              Notification n = inv.getArgument(0);
              if (n.getId() == null) {
                var field = Notification.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(n, idSeq.getAndIncrement());
              }
              return n;
            });
    when(attemptRepository.save(any(NotificationAttempt.class)))
        .thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void successOnFirstTryMarksBothChannelsDelivered() {
    SendNotificationRequest req =
        SendNotificationRequest.paymentCompleted(
            "PAY-100",
            5,
            "ElectroCo",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"),
            new BigDecimal("102.50"),
            FIXED_NOW);

    List<NotificationResponse> results = service.send(req);

    assertEquals(2, results.size());
    for (NotificationResponse res : results) {
      assertEquals(NotificationStatus.DELIVERED, res.status());
      assertEquals(1, res.attempts());
      assertNull(res.nextAttemptAt());
      assertEquals(1, res.attemptHistory().size());
      assertEquals(NotificationAttemptResult.SUCCESS, res.attemptHistory().get(0).result());
    }
  }

  @Test
  void failThenSucceedUsesConfiguredIntervalAndBecomesDelivered() {
    doThrow(new NotificationDeliveryException("SMS temporary timeout"))
        .doNothing()
        .when(smsProvider)
        .sendSms(eq(5), any());

    SendNotificationRequest req =
        SendNotificationRequest.paymentFailed("PAY-101", 5, "Biller refused");
    List<NotificationResponse> initial = service.send(req);

    NotificationResponse smsInitial =
        initial.stream()
            .filter(r -> r.channel() == NotificationChannel.SMS)
            .findFirst()
            .orElseThrow();
    NotificationResponse pushInitial =
        initial.stream()
            .filter(r -> r.channel() == NotificationChannel.PUSH)
            .findFirst()
            .orElseThrow();

    assertEquals(NotificationStatus.PENDING, smsInitial.status());
    assertEquals(1, smsInitial.attempts());
    assertEquals(FIXED_NOW.plusSeconds(45), smsInitial.nextAttemptAt());
    assertEquals(NotificationStatus.DELIVERED, pushInitial.status());

    Notification pendingSms =
        new Notification(
            "PAY-101", 5, NotificationChannel.SMS, "PAYMENT_FAILED", "body", FIXED_NOW);
    pendingSms.recordFailure("SMS temporary timeout", 4, FIXED_NOW.plusSeconds(45));
    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            eq(NotificationStatus.PENDING), any()))
        .thenReturn(List.of(pendingSms));

    int retried = service.retryPendingNotifications();
    assertEquals(1, retried);
    assertEquals(NotificationStatus.DELIVERED, pendingSms.getStatus());
    assertEquals(2, pendingSms.getAttempts());
    assertNull(pendingSms.getNextAttemptAt());
  }

  @Test
  void failAllMarksUndeliveredAfterFourAttemptsWhilePushRemainsDelivered() {
    doThrow(new NotificationDeliveryException("SMS provider down"))
        .when(smsProvider)
        .sendSms(eq(5), any());
    doNothing().when(pushProvider).sendPush(eq(5), any());

    SendNotificationRequest req =
        SendNotificationRequest.paymentCompleted(
            "PAY-102",
            5,
            "AquaCo",
            new BigDecimal("50.00"),
            new BigDecimal("2.50"),
            new BigDecimal("52.50"),
            FIXED_NOW);
    List<NotificationResponse> initial = service.send(req);

    NotificationResponse sms =
        initial.stream()
            .filter(r -> r.channel() == NotificationChannel.SMS)
            .findFirst()
            .orElseThrow();
    NotificationResponse push =
        initial.stream()
            .filter(r -> r.channel() == NotificationChannel.PUSH)
            .findFirst()
            .orElseThrow();

    assertEquals(NotificationStatus.PENDING, sms.status());
    assertEquals(1, sms.attempts());
    assertEquals(NotificationStatus.DELIVERED, push.status());
    assertEquals(1, push.attempts());

    // Simulate 3 scheduled retries on the same SMS notification (attempts 2, 3, 4)
    Notification smsEntity =
        new Notification(
            "PAY-102", 5, NotificationChannel.SMS, "PAYMENT_COMPLETED", "body", FIXED_NOW);
    smsEntity.recordFailure("SMS provider down", 4, FIXED_NOW.plusSeconds(45));
    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            eq(NotificationStatus.PENDING), any()))
        .thenReturn(List.of(smsEntity));

    service.retryPendingNotifications();
    assertEquals(NotificationStatus.PENDING, smsEntity.getStatus());
    assertEquals(2, smsEntity.getAttempts());

    service.retryPendingNotifications();
    assertEquals(NotificationStatus.PENDING, smsEntity.getStatus());
    assertEquals(3, smsEntity.getAttempts());

    service.retryPendingNotifications();
    assertEquals(NotificationStatus.UNDELIVERED, smsEntity.getStatus());
    assertEquals(4, smsEntity.getAttempts());
    assertNull(smsEntity.getNextAttemptAt());
    assertNotNull(smsEntity.getLastError());
  }

  @Test
  void getByPaymentReferenceReturnsAttemptHistoryAndRejectsBlank() {
    assertThrows(
        InvalidNotificationRequestException.class, () -> service.getByPaymentReference(" "));

    Notification n =
        new Notification(
            "PAY-200", 7, NotificationChannel.SMS, "PAYMENT_FAILED", "body", FIXED_NOW);
    n.markDelivered();
    when(notificationRepository.findByPaymentReferenceOrderByIdAsc("PAY-200"))
        .thenReturn(List.of(n));
    when(attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(any()))
        .thenReturn(
            List.of(
                new NotificationAttempt(1, 1, FIXED_NOW, NotificationAttemptResult.SUCCESS, null)));

    List<NotificationResponse> responses = service.getByPaymentReference("PAY-200");
    assertEquals(1, responses.size());
    assertEquals(1, responses.get(0).attemptHistory().size());
    verify(notificationRepository).findByPaymentReferenceOrderByIdAsc("PAY-200");
  }

  @Test
  void concurrentDuplicateOnOneChannelDoesNotAffectOtherChannel() {
    when(notificationRepository.save(any(Notification.class)))
        .thenAnswer(
            inv -> {
              Notification n = inv.getArgument(0);
              if (n.getChannel() == NotificationChannel.SMS) {
                throw new DataIntegrityViolationException("Unique constraint violation");
              }
              var field = Notification.class.getDeclaredField("id");
              field.setAccessible(true);
              field.set(n, 2);
              return n;
            });

    SendNotificationRequest req =
        SendNotificationRequest.paymentRefunded(
            "PAY-300", 5, new BigDecimal("75.00"), "Approved refund");

    List<NotificationResponse> responses = service.send(req);

    assertEquals(1, responses.size());
    assertEquals(NotificationChannel.PUSH, responses.get(0).channel());
    assertEquals("PAYMENT_REFUNDED", responses.get(0).templateCode());
    assertEquals(NotificationStatus.DELIVERED, responses.get(0).status());
    verify(pushProvider).sendPush(eq(5), any());
  }

  @Test
  void sendRejectsInvalidRequestAndTruncatesLongProviderErrors() {
    assertThrows(InvalidNotificationRequestException.class, () -> service.send(null));
    assertThrows(
        InvalidNotificationRequestException.class,
        () -> service.send(SendNotificationRequest.paymentFailed("PAY-X", 0, "Reason")));

    String longError = "E".repeat(600);
    doThrow(new NotificationDeliveryException(longError)).when(smsProvider).sendSms(eq(5), any());
    doNothing().when(pushProvider).sendPush(eq(5), any());

    List<NotificationResponse> results =
        service.send(SendNotificationRequest.paymentFailed("PAY-LONG", 5, "Refused"));
    NotificationResponse sms =
        results.stream()
            .filter(r -> r.channel() == NotificationChannel.SMS)
            .findFirst()
            .orElseThrow();
    assertEquals(500, sms.lastError().length());
    assertEquals(500, sms.attemptHistory().get(0).errorMessage().length());
  }
}
