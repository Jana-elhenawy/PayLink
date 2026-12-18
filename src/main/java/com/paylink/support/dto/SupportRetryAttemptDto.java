package com.paylink.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Biller re-query / retry attempt record shown in support payment history (AC-20.2). */
@Schema(description = "Biller recovery retry attempt")
public record SupportRetryAttemptDto(
    @Schema(description = "1-based retry attempt number", example = "1") int attemptNumber,
    @Schema(description = "Retry outcome", example = "UNKNOWN") String outcome,
    @Schema(description = "Retry detail") String detail,
    @Schema(description = "UTC timestamp of attempt") Instant attemptedAt) {}
