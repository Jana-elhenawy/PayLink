package com.paylink.notification.dto;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** API DTO representing per-channel notification status and retry history for support. */
@Schema(description = "Per-channel notification status and delivery attempt history")
public record NotificationResponse(
    @Schema(description = "Internal notification ID", example = "1") Integer id,
    @Schema(description = "Payment reference", example = "PAY-1001") String paymentReference,
    @Schema(description = "Recipient customer user ID", example = "5") Integer userId,
    @Schema(description = "Delivery channel", example = "SMS") NotificationChannel channel,
    @Schema(description = "Notification template code", example = "PAYMENT_COMPLETED")
        String templateCode,
    @Schema(description = "Current delivery status", example = "DELIVERED")
        NotificationStatus status,
    @Schema(description = "Total delivery attempts made", example = "1") int attempts,
    @Schema(description = "Next scheduled retry timestamp (UTC) when PENDING")
        Instant nextAttemptAt,
    @Schema(description = "Last provider error message when failed") String lastError,
    @Schema(description = "UTC creation timestamp", example = "2026-12-15T12:00:00Z")
        Instant createdAt,
    @Schema(description = "Ordered list of delivery attempts")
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
