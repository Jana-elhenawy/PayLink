package com.paylink.payment.state;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.util.EnumSet;
import java.util.Set;

/**
 * State after dispatch to biller; resolves to {@code COMPLETED}, {@code FAILED}, or {@code
 * UNKNOWN}.
 */
final class SentToBillerState extends AbstractPaymentState {

  private static final Set<PaymentStatus> ALLOWED_TARGETS =
      EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.UNKNOWN);

  @Override
  public PaymentStatus getStatus() {
    return PaymentStatus.SENT_TO_BILLER;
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
        "Biller confirmed payment",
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

  @Override
  public void markUnknown(Payment payment, String reasonMessage, String trigger) {
    payment.applyStateTransition(
        this,
        PaymentStatus.UNKNOWN,
        trigger,
        reasonMessage,
        null,
        null,
        null,
        "BILLER_OUTCOME_UNKNOWN",
        reasonMessage);
  }
}
