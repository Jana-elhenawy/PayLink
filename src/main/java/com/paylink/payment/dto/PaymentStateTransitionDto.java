package com.paylink.payment.dto;

import com.paylink.payment.model.PaymentStatus;
import java.time.Instant;

/** Recorded lifecycle state transition entry exposed in payment status responses. */
public record PaymentStateTransitionDto(
    PaymentStatus fromState,
    PaymentStatus toState,
    String triggerEvent,
    String reason,
    Instant transitionedAt) {}
