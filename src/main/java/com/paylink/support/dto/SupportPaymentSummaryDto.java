package com.paylink.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** Summary row returned by support payment search (US-20). */
@Schema(description = "Summary row for a payment in support search results")
public record SupportPaymentSummaryDto(
    @Schema(description = "Internal payment ID", example = "100") Integer paymentId,
    @Schema(description = "Unique payment reference", example = "PAY-1001") String paymentReference,
    @Schema(description = "Customer user ID", example = "5") Integer customerId,
    @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
    @Schema(description = "Bill amount in EGP", example = "100.00") BigDecimal amount,
    @Schema(description = "Service fee in EGP", example = "2.00") BigDecimal fee,
    @Schema(description = "Total debited amount in EGP", example = "102.00") BigDecimal total,
    @Schema(description = "Current payment state", example = "COMPLETED") String state,
    @Schema(description = "Agent user ID when initiated by an agent", example = "12")
        Integer agentId,
    @Schema(description = "POS terminal ID when applicable") String terminalId,
    @Schema(description = "UTC creation timestamp", example = "2026-12-15T12:00:00Z")
        Instant createdAt,
    @Schema(description = "UTC last-updated timestamp", example = "2026-12-15T12:00:05Z")
        Instant updatedAt) {}
