package com.paylink.topup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Agent cash top-up request on behalf of a customer (US-04, AC-04.3, AC-04.4). */
@Schema(description = "Agent cash top-up request for a customer")
public record AgentCashTopUpRequest(
    @Schema(
            description = "Target customer user account ID",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer customerUserId,
    @Schema(
            description = "Cash top-up amount in EGP (> 0.00, max 2 decimals)",
            example = "500.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal amount) {}
