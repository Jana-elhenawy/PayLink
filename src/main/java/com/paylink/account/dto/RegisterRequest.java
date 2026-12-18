package com.paylink.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Registration request payload (US-01). */
@Schema(description = "Customer registration request")
public record RegisterRequest(
    @Schema(
            description = "Customer full name",
            example = "Ali Hassan",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String fullName,
    @Schema(
            description = "Valid Egyptian mobile number (010/011/012/015 + 8 digits)",
            example = "01012345678",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String mobileNumber,
    @Schema(
            description = "Account password (minimum 8 characters)",
            example = "SecretPass123",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String password) {}
