package com.paylink.wallet.dto;

import com.paylink.domain.ledger.LedgerEntry;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Customer/Agent wallet transaction history entry (AC-03.2). */
@Schema(description = "Immutable ledger entry in wallet transaction history")
public record LedgerEntryResponse(
    @Schema(description = "Ledger entry ID", example = "101") Integer id,
    @Schema(description = "Entry type", example = "TOP_UP") String entryType,
    @Schema(description = "Entry direction", example = "CREDIT") String direction,
    @Schema(description = "Entry amount in EGP", example = "500.00") BigDecimal amount,
    @Schema(description = "Currency code", example = "EGP") String currencyCode,
    @Schema(description = "Associated payment reference when applicable", example = "PAY-1001")
        String paymentReference,
    @Schema(description = "Financial operation correlation ID") UUID operationId,
    @Schema(description = "Human-readable note") String note,
    @Schema(description = "UTC timestamp when entry was posted") LocalDateTime createdAt) {

  public static LedgerEntryResponse from(LedgerEntry entry) {
    return new LedgerEntryResponse(
        entry.getId(),
        entry.getEntryType().name(),
        entry.getDirection().name(),
        entry.getAmount(),
        entry.getCurrencyCode(),
        entry.getPaymentReference(),
        entry.getOperationId(),
        entry.getNote(),
        entry.getCreatedAt());
  }
}
