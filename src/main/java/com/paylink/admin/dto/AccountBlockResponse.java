package com.paylink.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Response payload for support account block and unblock operations (US-21). */
@Schema(description = "Account block/unblock operation result")
public record AccountBlockResponse(
    @Schema(description = "Target user account ID", example = "42") Integer userId,
    @Schema(description = "Current blocked state after the operation", example = "true")
        boolean blocked,
    @Schema(description = "Whether the account state changed", example = "true") boolean changed,
    @Schema(description = "Recorded reason", example = "Suspicious rapid payments") String reason,
    @Schema(description = "UTC timestamp when blocked (null when unblocked)") Instant blockedAt,
    @Schema(description = "Human-readable status message", example = "Account blocked successfully")
        String message) {}
