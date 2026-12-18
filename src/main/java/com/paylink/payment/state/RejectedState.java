package com.paylink.payment.state;

import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Terminal state representing a payment rejected before funds were held. */
final class RejectedState extends AbstractPaymentState {

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.REJECTED;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return EnumSet.noneOf(PaymentStatus.class);
  }
}
