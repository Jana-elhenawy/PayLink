package com.paylink.payment.recovery;

/** Result of one recovery attempt against a biller for an {@code UNKNOWN} payment. */
public enum RecoveryOutcome {
  /** Biller confirmed payment; hold captured and payment completed. */
  CONFIRMED,
  /** Biller definitively refused; payment failed and held funds released. */
  REFUSED_AND_REFUNDED,
  /** Outcome still inconclusive; another check has been scheduled. */
  RETRY_SCHEDULED,
  /** Three attempts were inconclusive; the payment is flagged for reconciliation. */
  RETRIES_EXHAUSTED,
  /** Payment was not eligible for recovery (wrong state, not due, or already flagged). */
  SKIPPED
}
