package com.paylink.biller.contract;

import com.paylink.payment.port.BillerPort.BillerOutcome;
import java.time.Instant;

/**
 * Provider-independent callback representation.
 *
 * <p>The raw payload is never stored or logged; only its hash is retained for duplicate detection
 * and support investigation.
 */
public record BillerCallback(
    String providerCode,
    String eventId,
    String paymentReference,
    BillerOutcome outcome,
    String payloadHash,
    Instant receivedAt) {

  public BillerCallback {
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference must not be blank");
    }
  }
}
