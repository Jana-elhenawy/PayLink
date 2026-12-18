package com.paylink.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Biller response record shown in support payment history (AC-20.2). */
@Schema(description = "Biller response summary")
public record SupportBillerResponseDto(
    @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
    @Schema(description = "Biller response/error code", example = "00") String responseCode,
    @Schema(description = "Outcome status", example = "COMPLETED") String status,
    @Schema(description = "Biller message") String message,
    @Schema(description = "UTC response timestamp") Instant occurredAt) {}
