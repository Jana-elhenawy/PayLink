package com.paylink.payment.port;

import com.paylink.payment.port.BillerPort.BillerOutcome;
import java.time.Instant;

/** Normalized result of a biller status re-query. */
public record BillerStatusResult(
    BillerOutcome outcome,
    String billerTransactionReference,
    String errorCode,
    String errorMessage,
    Instant observedAt) {

  public static BillerStatusResult unknown(String message) {
    return new BillerStatusResult(BillerOutcome.UNKNOWN, null, null, message, Instant.now());
  }
}
