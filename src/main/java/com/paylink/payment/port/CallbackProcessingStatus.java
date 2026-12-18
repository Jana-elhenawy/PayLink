package com.paylink.payment.port;

/** Durable processing states for a normalized provider callback. */
public enum CallbackProcessingStatus {
  /** Recorded and awaiting payment processing; safe to republish after a duplicate callback. */
  PENDING,
  /** Payment processing finished without a financial action or after a successful action. */
  APPLIED,
  /** Payment processing intentionally skipped the callback (conflict or non-final outcome). */
  IGNORED,
  /** Payment processing failed and remains recoverable through a later retry. */
  FAILED
}
