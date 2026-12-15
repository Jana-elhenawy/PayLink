package com.paylink.notification.dto;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import java.time.Instant;
import java.util.List;

/** API DTO representing per-channel notification status and retry history for support. */
public record NotificationResponse(
    Integer id,
    String paymentReference,
    Integer userId,
    NotificationChannel channel,
    String templateCode,
    NotificationStatus status,
    int attempts,
    Instant nextAttemptAt,
    String lastError,
    Instant createdAt,
    List<NotificationAttemptResponse> attemptHistory) {

  public static NotificationResponse from(
      Notification notification, List<NotificationAttemptResponse> attemptHistory) {
    return new NotificationResponse(
        notification.getId(),
        notification.getPaymentReference(),
        notification.getUserId(),
        notification.getChannel(),
        notification.getTemplateCode(),
        notification.getStatus(),
        notification.getAttempts(),
        notification.getNextAttemptAt(),
        notification.getLastError(),
        notification.getCreatedAt(),
        attemptHistory);
  }
}
