package com.paylink.payment.state;

import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Base state rejecting all transitions by default; concrete states override only valid paths. */
abstract class AbstractPaymentState implements PaymentState {

  private static final Logger log = LoggerFactory.getLogger(AbstractPaymentState.class);

  @Override
  public void holdFunds(Payment payment, String holdReference, String trigger) {
    throw illegalTransition(payment, PaymentStatus.FUNDS_HELD);
  }

  @Override
  public void reject(Payment payment, String reasonCode, String reasonMessage, String trigger) {
    throw illegalTransition(payment, PaymentStatus.REJECTED);
  }

  @Override
  public void sendToBiller(Payment payment, String trigger) {
    throw illegalTransition(payment, PaymentStatus.SENT_TO_BILLER);
  }

  @Override
  public void complete(Payment payment, String billerTransactionReference, String trigger) {
    throw illegalTransition(payment, PaymentStatus.COMPLETED);
  }

  @Override
  public void fail(
      Payment payment,
      String reasonCode,
      String reasonMessage,
      String billerErrorCode,
      String trigger) {
    throw illegalTransition(payment, PaymentStatus.FAILED);
  }

  @Override
  public void markUnknown(Payment payment, String reasonMessage, String trigger) {
    throw illegalTransition(payment, PaymentStatus.UNKNOWN);
  }

  @Override
  public void refund(Payment payment, String trigger) {
    throw illegalTransition(payment, PaymentStatus.REFUNDED);
  }

  protected InvalidPaymentStateTransitionException illegalTransition(
      Payment payment, PaymentStatus target) {
    log.warn(
        "Refused illegal payment state transition from {} to {} for payment {}",
        getStatus(),
        target,
        payment.getReference());
    return new InvalidPaymentStateTransitionException(getStatus(), target);
  }
}
