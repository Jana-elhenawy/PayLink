package com.paylink.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Admin request to upgrade a customer from BASIC to VERIFIED (US-02). */
@Schema(description = "Verification upgrade request")
public record VerificationUpgradeRequest(
    @Schema(
            description = "Required non-blank reason for upgrading verification level",
            example = "National ID KYC verified",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String reason) {}
