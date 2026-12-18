package com.paylink.payment.state;

import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Terminal state representing a failed payment whose hold has been released. */
final class RefundedState extends AbstractPaymentState {

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.REFUNDED;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return EnumSet.noneOf(PaymentStatus.class);
  }
}
