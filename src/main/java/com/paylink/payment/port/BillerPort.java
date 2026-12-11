package com.paylink.payment.port;

import java.math.BigDecimal;

/**
 * Integration boundary for Amgad's Biller Integration module.
 *
 * <p>Hides protocol-specific adapters (ElectroCo, AquaCo, TopUpNet, etc.) behind uniform commands
 * and normalized outcomes.
 */
public interface BillerPort {

  BillerInquiryResult inquire(BillerInquiryCommand command);

  BillerPaymentResult submitPayment(BillerPaymentCommand command);

  record BillerInquiryCommand(
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal requestedAmount) {}

  record BillerInquiryResult(
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal billAmount,
      String billerReference,
      boolean billFound,
      String errorCode,
      String errorMessage) {}

  record BillerPaymentCommand(
      String paymentReference,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal amount) {}

  record BillerPaymentResult(
      BillerOutcome status,
      String billerTransactionReference,
      String errorCode,
      String errorMessage) {}

  enum BillerOutcome {
    /** Biller definitively confirmed payment completion (e.g., ElectroCo, AquaCo success). */
    CONFIRMED,
    /** Async acceptance (e.g., TopUpNet ACCEPTED); payment remains pending in SENT_TO_BILLER. */
    ACCEPTED,
    /** Definitive biller refusal; transitions payment to FAILED. */
    REFUSED,
    /** Timeout, network error, or unmapped biller response; transitions payment to UNKNOWN. */
    UNKNOWN
  }
}
