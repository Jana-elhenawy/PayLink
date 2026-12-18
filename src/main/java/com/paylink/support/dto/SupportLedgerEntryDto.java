package com.paylink.support.dto;

import com.paylink.domain.ledger.LedgerEntry;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Read-only DTO representing a ledger entry linked to a payment (AC-20.2). */
@Schema(description = "Immutable ledger entry linked to a payment")
public record SupportLedgerEntryDto(
    @Schema(description = "Internal ledger entry ID", example = "101") Integer id,
    @Schema(description = "Ledger entry type", example = "PAYMENT_HOLD") String entryType,
    @Schema(description = "Entry direction", example = "DEBIT") String direction,
    @Schema(description = "Entry amount in EGP", example = "102.00") BigDecimal amount,
    @Schema(description = "ISO currency code", example = "EGP") String currencyCode,
    @Schema(
            description = "Financial operation UUID",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID operationId,
    @Schema(description = "Linked audit record ID", example = "12") Integer auditRecordId,
    @Schema(description = "Human-readable note") String note,
    @Schema(description = "UTC timestamp when posted") LocalDateTime createdAt) {

  public static SupportLedgerEntryDto from(LedgerEntry entry) {
    return new SupportLedgerEntryDto(
        entry.getId(),
        entry.getEntryType().name(),
        entry.getDirection().name(),
        entry.getAmount(),
        entry.getCurrencyCode(),
        entry.getOperationId(),
        entry.getAuditRecordId(),
        entry.getNote(),
        entry.getCreatedAt());
  }
}
