package com.paylink.biller.contract;

/**
 * Internal status re-query command used when the payment module supports re-query orchestration.
 */
public record BillerStatusCommand(
    String paymentReference,
    String billerCode,
    String serviceCode,
    String accountIdentifier,
    String billerTransactionReference) {}
