package com.paylink.payment.event;

import java.time.Instant;

/** Published after a payment reaches the terminal {@code FAILED} state. */
public record PaymentFailedEvent(
    Integer paymentId,
    String paymentReference,
    String reasonCode,
    String reasonMessage,
    Instant occurredAt) {}
