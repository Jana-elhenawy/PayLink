package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Definitively failed payment awaiting hold release to {@code REFUNDED}. */
final class FailedState extends AbstractPaymentState {

  private static final Set<PaymentStatus> ALLOWED_TARGETS = EnumSet.of(PaymentStatus.REFUNDED);

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.FAILED;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return ALLOWED_TARGETS;
  }

  @Override
  public void refund(Payment payment, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.REFUNDED,
        trigger,
        "Held funds released to wallet",
        null,
        null,
        null,
        null,
        null);
  }
}
