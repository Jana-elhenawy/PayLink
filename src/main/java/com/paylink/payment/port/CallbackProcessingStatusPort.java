package com.paylink.payment.port;

/**
 * Payment-owned seam for updating the durable callback idempotency record.
 *
 * <p>The biller module owns persistence; PaymentProcessing only needs to record whether a
 * normalized event was applied or failed so retries remain recoverable.
 */
public interface CallbackProcessingStatusPort {

  void markApplied(String eventKey);

  void markIgnored(String eventKey, String reasonCode);

  void markFailed(String eventKey, String reasonCode);
}
