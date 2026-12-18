package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/** Initial state allowing transitions to {@code FUNDS_HELD} or {@code REJECTED}. */
final class InitiatedState extends AbstractPaymentState {

  private static final Set<PaymentStatus> ALLOWED_TARGETS =
      EnumSet.of(PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED);

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.INITIATED;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return ALLOWED_TARGETS;
  }

  @Override
  public void holdFunds(Payment payment, String holdReference, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.FUNDS_HELD,
        trigger,
        "Funds held in wallet",
        holdReference,
        null,
        null,
        null,
        null);
  }

  @Override
  public void reject(Payment payment, String reasonCode, String reasonMessage, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.REJECTED,
        trigger,
        reasonMessage,
        null,
        null,
        null,
        reasonCode,
        reasonMessage);
  }
}
