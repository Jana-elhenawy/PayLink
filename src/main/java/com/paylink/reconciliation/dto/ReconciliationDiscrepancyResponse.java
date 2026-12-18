package com.paylink.reconciliation.dto;

import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import java.math.BigDecimal;

/** API representation of one reconciliation discrepancy. */
public record ReconciliationDiscrepancyResponse(
    Integer discrepancyId,
    String paymentReference,
    DiscrepancyType type,
    DiscrepancySeverity severity,
    String billerStatus,
    String paylinkStatus,
    BigDecimal billerAmount,
    BigDecimal paylinkAmount,
    String details) {}
