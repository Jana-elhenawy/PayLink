package com.paylink.support.dto;

import com.paylink.domain.ledger.LedgerEntry;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Read-only DTO representing a ledger entry linked to a payment (AC-20.2). */
public record SupportLedgerEntryDto(
    Integer id,
    String entryType,
    String direction,
    BigDecimal amount,
    String currencyCode,
    UUID operationId,
    Integer auditRecordId,
    String note,
    LocalDateTime createdAt) {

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
