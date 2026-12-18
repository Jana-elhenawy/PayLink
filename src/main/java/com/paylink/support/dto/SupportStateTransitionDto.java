package com.paylink.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Ordered state transition entry in a payment's lifecycle history (AC-20.1). */
@Schema(description = "Payment state transition record")
public record SupportStateTransitionDto(
    @Schema(description = "Previous state", example = "SENT_TO_BILLER") String fromState,
    @Schema(description = "New state", example = "COMPLETED") String toState,
    @Schema(description = "Triggering event", example = "BILLER_CONFIRMED") String trigger,
    @Schema(description = "UTC transition timestamp") Instant occurredAt) {}
