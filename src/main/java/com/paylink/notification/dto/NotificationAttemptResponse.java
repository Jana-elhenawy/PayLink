package com.paylink.notification.dto;

import com.paylink.notification.model.NotificationAttempt;
import com.paylink.notification.model.NotificationAttemptResult;
import java.time.Instant;

/** API DTO representing a single notification delivery attempt. */
public record NotificationAttemptResponse(
    Integer id,
    int attemptNumber,
    Instant attemptedAt,
    NotificationAttemptResult result,
    String errorMessage) {

  public static NotificationAttemptResponse from(NotificationAttempt attempt) {
    return new NotificationAttemptResponse(
        attempt.getId(),
        attempt.getAttemptNumber(),
        attempt.getAttemptedAt(),
        attempt.getResult(),
        attempt.getErrorMessage());
  }
}
