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

  /**
   * Re-queries the biller for a payment whose original outcome was inconclusive.
   *
   * <p>The default implementation reports {@code UNKNOWN} so existing Biller integration
   * implementations and test doubles from Parts 1 and 2 remain source-compatible. Real adapters can
   * override it once provider-specific status endpoints are wired.
   */
  default BillerStatusResponse checkPaymentStatus(String paymentReference) {
    return BillerStatusResponse.unknown(
        "Biller status inquiry is not supported by this integration.");
  }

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

  /** Normalized answer to a status re-query for an {@code UNKNOWN} payment. */
  record BillerStatusResponse(
      BillerOutcome status,
      String billerTransactionReference,
      String errorCode,
      String errorMessage) {

    public static BillerStatusResponse unknown(String message) {
      return new BillerStatusResponse(BillerOutcome.UNKNOWN, null, null, message);
    }
  }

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
