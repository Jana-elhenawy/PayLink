package com.paylink.reconciliation.event;

import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Published once per discrepancy detected during a nightly reconciliation run.
 *
 * <p>Support and administration modules can consume it to open manual-resolution tickets.
 */
public record ReconciliationDiscrepancyDetectedEvent(
    Integer runId,
    String billerCode,
    LocalDate settlementDate,
    String paymentReference,
    DiscrepancyType type,
    DiscrepancySeverity severity,
    BigDecimal billerAmount,
    BigDecimal paylinkAmount,
    Instant occurredAt) {}
