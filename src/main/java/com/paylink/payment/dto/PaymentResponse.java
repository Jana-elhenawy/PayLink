package com.paylink.payment.dto;

import com.paylink.payment.model.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** API representation of a payment resource. */
public record PaymentResponse(
    Integer id,
    String reference,
    String idempotencyKey,
    Integer userId,
    Integer walletId,
    String billerCode,
    String serviceCode,
    String accountIdentifier,
    BigDecimal billAmount,
    BigDecimal fee,
    BigDecimal totalAmount,
    String currency,
    PaymentStatus status,
    String reasonCode,
    String reasonMessage,
    Instant createdAt,
    Instant updatedAt) {}
