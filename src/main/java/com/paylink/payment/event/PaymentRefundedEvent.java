package com.paylink.payment.event;

import java.math.BigDecimal;
import java.time.Instant;

/** Published after held funds are released and the payment reaches {@code REFUNDED}. */
public record PaymentRefundedEvent(
    Integer paymentId,
    String paymentReference,
    BigDecimal refundedAmount,
    String reason,
    Instant occurredAt) {}
