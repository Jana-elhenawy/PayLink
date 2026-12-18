package com.paylink.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Request payload for blocking or unblocking a user account (AC-21.3). */
@Schema(description = "Request payload for blocking or unblocking a user account")
public record AccountBlockRequest(
    @Schema(
            description = "Non-blank reason for blocking or unblocking",
            example = "Suspicious rapid payments",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String reason) {}
