package com.paylink.topup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Simulated card top-up request (US-04, AC-04.1, AC-04.7). */
@Schema(description = "Simulated card top-up request (no real card PII)")
public record CardTopUpRequest(
    @Schema(
            description = "Top-up amount in EGP (> 0.00, max 2 decimals)",
            example = "500.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal amount,
    @Schema(
            description = "Simulated card test token (e.g. tok_ok, tok_decline)",
            example = "tok_ok",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String cardToken,
    @Schema(description = "Optional target wallet ID; must match caller's own wallet if supplied")
        Integer targetWalletId) {}
