package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import com.paylink.payment.model.PaymentStatus;
import org.springframework.http.HttpStatus;

/** Thrown when an illegal payment lifecycle state transition is attempted. */
public class InvalidPaymentStateTransitionException extends PayLinkException {

  public InvalidPaymentStateTransitionException(PaymentStatus from, PaymentStatus to) {
    super(
        "INVALID_STATE_TRANSITION",
        "Illegal payment state transition from " + from + " to " + to,
        HttpStatus.CONFLICT);
  }
}
