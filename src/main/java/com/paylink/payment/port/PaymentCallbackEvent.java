package com.paylink.payment.port;

import com.paylink.payment.port.BillerPort.BillerOutcome;
import java.time.Instant;

/**
 * Payment-owned integration event for a normalized provider callback.
 *
 * <p>The biller module publishes this type after it has authenticated and durably recorded the raw
 * callback. PaymentProcessing consumes it without importing any biller implementation class.
 */
public record PaymentCallbackEvent(
    String eventKey,
    String externalEventId,
    String paymentReference,
    BillerOutcome outcome,
    String errorCode,
    String errorMessage,
    String billerTransactionReference,
    Instant occurredAt) {}
