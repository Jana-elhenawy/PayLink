package com.paylink.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Callback event record (including ignored duplicates) shown in support payment history. */
@Schema(description = "Biller callback event record")
public record SupportCallbackDto(
    @Schema(description = "Provider callback event ID", example = "CB-9001") String eventId,
    @Schema(description = "Callback outcome", example = "CONFIRMED") String callbackStatus,
    @Schema(description = "True if duplicate/conflicting callback was ignored", example = "false")
        boolean duplicateIgnored,
    @Schema(description = "UTC timestamp when callback was received") Instant receivedAt) {}
