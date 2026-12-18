package com.paylink.payment.fraud;

/** One link in the pre-payment Chain of Responsibility. */
public interface PaymentValidationHandler {

  void validate(PaymentValidationContext context);
}
