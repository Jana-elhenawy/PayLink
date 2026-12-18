package com.paylink.notification.dto;

import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationAttemptResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** API DTO representing a single notification delivery attempt. */
@Schema(description = "Single notification delivery attempt")
public record NotificationAttemptResponse(
    @Schema(description = "Internal attempt ID", example = "1") Integer id,
    @Schema(description = "1-based attempt number", example = "1") int attemptNumber,
    @Schema(description = "UTC timestamp of attempt", example = "2026-12-15T12:00:00Z")
        Instant attemptedAt,
    @Schema(description = "Attempt outcome", example = "SUCCESS") NotificationAttemptResult result,
    @Schema(description = "Provider error message when FAILED") String errorMessage) {

  public static NotificationAttemptResponse from(NotificationAttempt attempt) {
    return new NotificationAttemptResponse(
        attempt.getId(),
        attempt.getAttemptNumber(),
        attempt.getAttemptedAt(),
        attempt.getResult(),
        attempt.getErrorMessage());
  }
}
