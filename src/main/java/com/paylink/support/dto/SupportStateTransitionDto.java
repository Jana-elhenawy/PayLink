package com.paylink.support.dto;

import java.time.Instant;

/** Ordered state transition entry in a payment's lifecycle history (AC-20.1). */
public record SupportStateTransitionDto(
    String fromState, String toState, String trigger, Instant occurredAt) {}
