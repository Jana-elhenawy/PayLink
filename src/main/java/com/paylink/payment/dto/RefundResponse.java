package com.paylink.payment.dto;

import com.paylink.payment.model.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** API representation of a completed refund. */
public record RefundResponse(
    Integer paymentId,
    String paymentReference,
    PaymentStatus status,
    BigDecimal refundedAmount,
    String reason,
    Instant refundedAt) {}
