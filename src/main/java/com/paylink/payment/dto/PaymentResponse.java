package com.paylink.payment.dto;

import com.paylink.payment.model.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** API representation of a payment resource. */
public record PaymentResponse(
    UUID id,
    String reference,
    String idempotencyKey,
    UUID userId,
    UUID walletId,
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
