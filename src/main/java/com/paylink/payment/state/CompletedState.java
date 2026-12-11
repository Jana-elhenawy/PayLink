package com.paylink.payment.state;

import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Terminal state representing a biller-confirmed payment. */
final class CompletedState extends AbstractPaymentState {

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.COMPLETED;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return EnumSet.noneOf(PaymentStatus.class);
  }
}
