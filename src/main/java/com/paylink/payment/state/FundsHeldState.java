package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** State after wallet hold succeeds; only allows dispatching to the biller. */
final class FundsHeldState extends AbstractPaymentState {

  private static final Set<PaymentStatus> ALLOWED_TARGETS =
      EnumSet.of(PaymentStatus.SENT_TO_BILLER);

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.FUNDS_HELD;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return ALLOWED_TARGETS;
  }

  @Override
  public void sendToBiller(Payment payment, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.SENT_TO_BILLER,
        trigger,
        "Payment dispatched to biller",
        null,
        null,
        null,
        null,
        null);
  }
}
