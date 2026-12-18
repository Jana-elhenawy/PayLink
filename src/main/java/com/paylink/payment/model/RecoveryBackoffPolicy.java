package com.paylink.payment.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Backoff policy for re-checking payments whose biller outcome is still {@code UNKNOWN}.
 *
 * <p>Attempt 1 runs one minute after the payment enters {@code UNKNOWN}, attempt 2 five minutes
 * after attempt 1, and attempt 3 fifteen minutes after attempt 2. After three attempts the payment
 * is flagged for reconciliation instead of being refunded automatically.
 */
@Component
public class RecoveryBackoffPolicy {

  /** Maximum number of automatic status checks after a payment becomes {@code UNKNOWN}. */
  public static final int MAX_RETRIES = 3;

  private static final Duration FIRST_DELAY = Duration.ofMinutes(1);
  private static final Duration SECOND_DELAY = Duration.ofMinutes(5);
  private static final Duration THIRD_DELAY = Duration.ofMinutes(15);

  /** Returns the instant of the first recovery check, one minute after entering {@code UNKNOWN}. */
  public Instant firstRetryAt(Instant unknownSince) {
    Objects.requireNonNull(unknownSince, "unknownSince must not be null");
    return unknownSince.plus(FIRST_DELAY);
  }

  /**
   * Returns the next scheduled check after a completed attempt.
   *
   * @param completedAttempts number of attempts already performed, including the current one
   * @param attemptedAt instant at which the current attempt completed
   * @return the next retry instant, or empty when the retry budget is exhausted
   */
  public Optional<Instant> nextRetryAt(int completedAttempts, Instant attemptedAt) {
    Objects.requireNonNull(attemptedAt, "attemptedAt must not be null");
    return switch (completedAttempts) {
      case 1 -> Optional.of(attemptedAt.plus(SECOND_DELAY));
      case 2 -> Optional.of(attemptedAt.plus(THIRD_DELAY));
      default -> Optional.empty();
    };
  }
}
