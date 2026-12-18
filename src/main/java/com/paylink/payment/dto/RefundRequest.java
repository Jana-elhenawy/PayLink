package com.paylink.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Optional body for a refund request; the reason is informational only. */
@Schema(description = "Optional refund request payload")
public record RefundRequest(
    @Schema(
            description = "Optional informational reason for the refund",
            example = "Biller definitively refused",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String reason) {}
