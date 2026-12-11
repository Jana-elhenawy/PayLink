package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/**
 * Pending uncertain outcome state; resolves only to {@code COMPLETED} or {@code FAILED}.
 *
 * <p>Direct transition to {@code REFUNDED} is forbidden to prevent premature automatic refunds.
 */
final class UnknownState extends AbstractPaymentState {

  private static final Set<PaymentStatus> ALLOWED_TARGETS =
      EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED);

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.UNKNOWN;
  }

  @Override
  public Set<PaymentStatus> allowedTargets() {
    return ALLOWED_TARGETS;
  }

  @Override
  public void complete(Payment payment, String billerTransactionReference, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.COMPLETED,
        trigger,
        "Biller confirmed previously unknown payment",
        null,
        billerTransactionReference,
        null,
        null,
        null);
  }

  @Override
  public void fail(
      Payment payment,
      String reasonCode,
      String reasonMessage,
      String billerErrorCode,
      String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.FAILED,
        trigger,
        reasonMessage,
        null,
        null,
        billerErrorCode,
        reasonCode,
        reasonMessage);
  }
}
