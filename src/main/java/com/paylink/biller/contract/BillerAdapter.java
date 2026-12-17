package com.paylink.biller.contract;

import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;

/**
 * Stable contract implemented by every provider adapter.
 *
 * <p>Payment Processing depends only on {@code BillerPort} and never on an adapter implementation.
 * A new biller is added by registering one adapter bean and one catalog/provider configuration.
 */
public interface BillerAdapter {

  String providerCode();

  /**
   * Optional API version supported by this adapter (e.g. {@code "v2"}). Returning {@code null}
   * indicates a provider-wide adapter rather than a version-specific registration.
   */
  default String apiVersion() {
    return null;
  }

  BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing);

  BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing);

  default BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) {
    return BillerStatusResult.unknown("Status re-query is not supported by " + providerCode());
  }

  default CallbackHandlingResult handleCallback(BillerCallback callback, BillerRouting routing) {
    return CallbackHandlingResult.IGNORED;
  }

  default boolean supports(BillerRouting routing) {
    return providerCode().equalsIgnoreCase(routing.providerCode());
  }
}
