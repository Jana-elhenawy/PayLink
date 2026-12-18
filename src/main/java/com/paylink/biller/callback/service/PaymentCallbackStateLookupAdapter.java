package com.paylink.biller.callback.service;

import com.paylink.payment.port.PaymentCallbackStateLookup;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Bridges biller callback conflict detection to the payment-owned state lookup port. */
@Component
@Profile("billers")
public class PaymentCallbackStateLookupAdapter implements CallbackStateLookup {

  private final PaymentCallbackStateLookup paymentStateLookup;

  public PaymentCallbackStateLookupAdapter(PaymentCallbackStateLookup paymentStateLookup) {
    this.paymentStateLookup = paymentStateLookup;
  }

  @Override
  public Optional<CallbackPaymentState> findByReference(String paymentReference) {
    return paymentStateLookup
        .findByReference(paymentReference)
        .map(state -> new CallbackPaymentState(state.status(), state.finalState()));
  }
}
