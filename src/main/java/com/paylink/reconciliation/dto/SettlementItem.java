package com.paylink.reconciliation.dto;

import java.math.BigDecimal;

/**
 * One settlement line supplied by a biller.
 *
 * @param paymentReference PayLink payment reference settled by the biller
 * @param amount settled amount
 * @param billerStatus provider status, for example {@code PAID}, {@code CONFIRMED}, or {@code
 *     REVERSED}
 * @param billerTransactionId provider-side transaction identifier
 */
public record SettlementItem(
    String paymentReference, BigDecimal amount, String billerStatus, String billerTransactionId) {}
