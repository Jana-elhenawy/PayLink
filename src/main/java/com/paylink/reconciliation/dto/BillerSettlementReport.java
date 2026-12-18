package com.paylink.reconciliation.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Biller settlement report for one biller and one settlement date.
 *
 * @param billerCode biller whose settlements are compared
 * @param settlementDate settlement business date (interpreted in UTC)
 * @param items settlement lines; an empty list is valid and flags completed payments as missing
 */
public record BillerSettlementReport(
    String billerCode, LocalDate settlementDate, List<SettlementItem> items) {}
