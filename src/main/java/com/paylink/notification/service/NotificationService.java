package com.paylink.notification.service;

import com.paylink.notification.config.NotificationProperties;
import com.paylink.notification.dto.NotificationAttemptResponse;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.dto.SendNotificationRequest;
import com.paylink.notification.exception.InvalidNotificationRequestException;
import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationAttemptResult;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import com.paylink.notification.port.NotificationChannelStrategy;
import com.paylink.notification.repository.NotificationAttemptRepository;
import com.paylink.notification.repository.NotificationRepository;
import com.paylink.notification.template.NotificationTemplates;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinates per-channel notification creation, immediate delivery, DB-backed retries, and support
 * status queries (US-22, US-23, HC-5).
 *
 * <p>Provider failures are always caught and recorded on the notification without propagating,
 * ensuring payment state and ledger transactions are never affected.
 */
@Service
public class NotificationService {

  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationRepository notificationRepository;
  private final NotificationAttemptRepository attemptRepository;
  private final Map<NotificationChannel, NotificationChannelStrategy> strategies;
  private final NotificationTemplates templates;
  private final NotificationProperties properties;
  private final Clock clock;

  public NotificationService(
      NotificationRepository notificationRepository,
      NotificationAttemptRepository attemptRepository,
      List<NotificationChannelStrategy> strategyList,
      NotificationTemplates templates,
      NotificationProperties properties,
      Clock clock) {
    this.notificationRepository = notificationRepository;
    this.attemptRepository = attemptRepository;
    this.strategies = new EnumMap<>(NotificationChannel.class);
    for (NotificationChannelStrategy strategy : strategyList) {
      this.strategies.put(strategy.channel(), strategy);
    }
    this.templates = templates;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Creates one notification per channel ({@code SMS}, {@code PUSH}) and attempts immediate
   * delivery independently for each channel.
   *
   * <p>Each channel is persisted and delivered independently: a unique-constraint conflict ({@link
   * DataIntegrityViolationException} from concurrent/duplicate events) or a provider failure on one
   * channel never affects the other channel or the caller.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public List<NotificationResponse> send(SendNotificationRequest request) {
    validateSendRequest(request);
    String body = renderBody(request);
    String templateCode = request.templateCode().name();
    String paymentReference = request.paymentReference().trim();
    Instant now = clock.instant();

    List<NotificationResponse> responses = new ArrayList<>();
    for (NotificationChannel channel : NotificationChannel.values()) {
      NotificationResponse response =
          sendForChannel(paymentReference, request.userId(), channel, templateCode, body, now);
      if (response != null) {
        responses.add(response);
      }
    }
    return responses;
  }

  private NotificationResponse sendForChannel(
      String paymentReference,
      Integer userId,
      NotificationChannel channel,
      String templateCode,
      String body,
      Instant now) {
    if (notificationRepository.existsByPaymentReferenceAndChannelAndTemplateCode(
        paymentReference, channel, templateCode)) {
      return null;
    }
    Notification notification =
        new Notification(paymentReference, userId, channel, templateCode, body, now);
    try {
      notification = notificationRepository.save(notification);
    } catch (DataIntegrityViolationException ex) {
      log.info(
          "Duplicate notification ignored for paymentReference={}, channel={}, template={}",
          paymentReference,
          channel,
          templateCode);
      return null;
    }
    NotificationAttempt attempt = attemptDelivery(notification);
    List<NotificationAttemptResponse> history =
        attempt != null ? List.of(NotificationAttemptResponse.from(attempt)) : List.of();
    return NotificationResponse.from(notification, history);
  }

  /** Processes all {@code PENDING} notifications whose {@code nextAttemptAt} is due. */
  @Transactional
  public int retryPendingNotifications() {
    Instant now = clock.instant();
    List<Notification> due =
        notificationRepository.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            NotificationStatus.PENDING, now);
    for (Notification notification : due) {
      attemptDelivery(notification);
    }
    return due.size();
  }

  /** Returns all per-channel notification statuses and attempt histories for a payment. */
  @Transactional(readOnly = true)
  public List<NotificationResponse> getByPaymentReference(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new InvalidNotificationRequestException("paymentReference must not be blank");
    }
    List<Notification> notifications =
        notificationRepository.findByPaymentReferenceOrderByIdAsc(paymentReference.trim());
    return notifications.stream()
        .map(
            n -> {
              List<NotificationAttemptResponse> history =
                  attemptRepository.findByNotificationIdOrderByAttemptNumberAsc(n.getId()).stream()
                      .map(NotificationAttemptResponse::from)
                      .toList();
              return NotificationResponse.from(n, history);
            })
        .toList();
  }

  private NotificationAttempt attemptDelivery(Notification notification) {
    Instant now = clock.instant();
    NotificationChannelStrategy strategy = strategies.get(notification.getChannel());
    if (strategy == null) {
      return recordFailure(
          notification, now, "No delivery strategy configured for " + notification.getChannel());
    }
    try {
      strategy.deliver(notification);
      notification.markDelivered();
      notificationRepository.save(notification);
      NotificationAttempt attempt =
          attemptRepository.save(
              new NotificationAttempt(
                  notification.getId(),
                  notification.getAttempts(),
                  now,
                  NotificationAttemptResult.SUCCESS,
                  null));
      log.info(
          "Notification delivered: notificationId={}, paymentReference={}, channel={}, attempt={}",
          notification.getId(),
          notification.getPaymentReference(),
          notification.getChannel(),
          notification.getAttempts());
      return attempt;
    } catch (RuntimeException ex) {
      return recordFailure(notification, now, ex.getMessage());
    }
  }

  private NotificationAttempt recordFailure(
      Notification notification, Instant now, String errorMessage) {
    int maxAttempts = 1 + Math.max(0, properties.getMaxRetries());
    Instant nextAttemptAt = now.plus(properties.getRetryInterval());
    String effectiveError =
        (errorMessage == null || errorMessage.isBlank()) ? "Delivery failed" : errorMessage;
    notification.recordFailure(effectiveError, maxAttempts, nextAttemptAt);
    notificationRepository.save(notification);
    NotificationAttempt attempt =
        attemptRepository.save(
            new NotificationAttempt(
                notification.getId(),
                notification.getAttempts(),
                now,
                NotificationAttemptResult.FAILED,
                effectiveError));
    log.warn(
        "Notification delivery failed: notificationId={}, paymentReference={}, channel={}, attempt={}, status={}",
        notification.getId(),
        notification.getPaymentReference(),
        notification.getChannel(),
        notification.getAttempts(),
        notification.getStatus());
    return attempt;
  }

  private String renderBody(SendNotificationRequest request) {
    return switch (request.templateCode()) {
      case PAYMENT_COMPLETED ->
          templates.renderPaymentCompleted(
              request.paymentReference(),
              request.biller(),
              request.amount(),
              request.fee(),
              request.total(),
              request.occurredAt());
      case PAYMENT_FAILED ->
          templates.renderPaymentFailed(request.paymentReference(), request.failureReason());
      case PAYMENT_REFUNDED ->
          templates.renderPaymentRefunded(
              request.paymentReference(), request.amount(), request.failureReason());
    };
  }

  private static void validateSendRequest(SendNotificationRequest request) {
    if (request == null) {
      throw new InvalidNotificationRequestException("Notification request must not be null");
    }
    if (request.paymentReference() == null || request.paymentReference().isBlank()) {
      throw new InvalidNotificationRequestException("paymentReference is required");
    }
    if (request.userId() == null || request.userId() <= 0) {
      throw new InvalidNotificationRequestException("userId must be positive");
    }
    if (request.templateCode() == null) {
      throw new InvalidNotificationRequestException("templateCode is required");
    }
  }
}
