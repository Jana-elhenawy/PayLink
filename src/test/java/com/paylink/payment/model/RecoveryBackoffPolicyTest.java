package com.paylink.payment.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** TDD Red Phase: UNKNOWN payments are re-checked after exactly 1, 5, and 15 minutes. */
class RecoveryBackoffPolicyTest {

  private static final Instant UNKNOWN_SINCE = Instant.parse("2026-12-15T10:00:00Z");

  private final RecoveryBackoffPolicy policy = new RecoveryBackoffPolicy();

  @Test
  @DisplayName("Attempt 1 is scheduled one minute after the payment enters UNKNOWN")
  void shouldScheduleFirstAttemptOneMinuteAfterUnknown() {
    assertThat(policy.firstRetryAt(UNKNOWN_SINCE))
        .isEqualTo(Instant.parse("2026-12-15T10:01:00Z"));
  }

  @Test
  @DisplayName("Attempt 2 is scheduled five minutes after attempt 1 completes")
  void shouldScheduleSecondAttemptFiveMinutesAfterFirstAttempt() {
    Instant firstAttempt = Instant.parse("2026-12-15T10:01:00Z");

    assertThat(policy.nextRetryAt(1, firstAttempt))
        .contains(Instant.parse("2026-12-15T10:06:00Z"));
  }

  @Test
  @DisplayName("Attempt 3 is scheduled fifteen minutes after attempt 2 completes")
  void shouldScheduleThirdAttemptFifteenMinutesAfterSecondAttempt() {
    Instant secondAttempt = Instant.parse("2026-12-15T10:06:00Z");

    assertThat(policy.nextRetryAt(2, secondAttempt))
        .contains(Instant.parse("2026-12-15T10:21:00Z"));
  }

  @Test
  @DisplayName("No further attempt is scheduled once three retries are exhausted")
  void shouldStopSchedulingAfterThreeRetries() {
    Instant thirdAttempt = Instant.parse("2026-12-15T10:21:00Z");

    assertThat(policy.nextRetryAt(3, thirdAttempt)).isEmpty();
    assertThat(policy.nextRetryAt(4, thirdAttempt)).isEmpty();
  }

  @Test
  @DisplayName("The retry budget is exactly three attempts")
  void shouldExposeMaxRetriesOfThree() {
    assertThat(RecoveryBackoffPolicy.MAX_RETRIES).isEqualTo(3);
  }
}
