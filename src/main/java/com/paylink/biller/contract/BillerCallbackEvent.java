package com.paylink.biller.contract;

import com.paylink.payment.port.BillerPort.BillerOutcome;
import java.time.Instant;

/**
 * Event published after a callback is accepted. Mazen's payment module can apply the lifecycle
 * transition without importing any provider-specific class.
 */
public record BillerCallbackEvent(
    String eventKey,
    String externalEventId,
    String paymentReference,
    BillerOutcome outcome,
    String errorCode,
    String errorMessage,
    Instant occurredAt) {}
