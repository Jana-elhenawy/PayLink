package com.paylink.payment.dto;

import com.paylink.payment.model.PaymentStatus;
import java.time.Instant;
import java.util.List;

/** Payment lifecycle status and ordered state transition history. */
public record PaymentStatusResponse(
    Integer id,
    String reference,
    PaymentStatus status,
    String reasonCode,
    String reasonMessage,
    Instant updatedAt,
    List<PaymentStateTransitionDto> transitions) {}
