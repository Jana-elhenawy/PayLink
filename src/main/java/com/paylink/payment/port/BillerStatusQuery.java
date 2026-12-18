package com.paylink.payment.port;

/**
 * Status re-query request for a payment whose original biller outcome was inconclusive.
 *
 * <p>Mirrors the biller integration module's status query contract while keeping Payment Processing
 * dependent only on its own port package.
 */
public record BillerStatusQuery(
    String paymentReference,
    String billerCode,
    String serviceCode,
    String accountIdentifier,
    String billerTransactionReference) {}
