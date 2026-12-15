package com.paylink.reconciliation.dto;

import com.paylink.reconciliation.model.ReconciliationStatus;
import java.time.LocalDate;
import java.util.List;

/** API representation of a persisted reconciliation run and its discrepancies. */
public record ReconciliationRunResponse(
    Integer runId,
    String billerCode,
    LocalDate settlementDate,
    ReconciliationStatus status,
    int billerItemCount,
    int paylinkPaymentCount,
    int matchedCount,
    int discrepancyCount,
    int criticalDiscrepancyCount,
    List<ReconciliationDiscrepancyResponse> discrepancies) {}
