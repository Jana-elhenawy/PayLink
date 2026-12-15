package com.paylink.payment.event;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Published after a payment reaches the terminal {@code COMPLETED} state.
 *
 * <p>Consumers (notifications, audit, analytics) react to the event instead of being coupled to the
 * payment orchestration.
 */
public record PaymentCompletedEvent(
    Integer paymentId,
    String paymentReference,
    String billerCode,
    BigDecimal totalAmount,
    Instant occurredAt) {}
