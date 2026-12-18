package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/**
 * Thrown when a pre-payment financial or fraud control rejects a payment.
 *
 * <p>The payment is transitioned to {@code REJECTED} before this exception is raised, so the
 * rejection is persisted while the API still returns the appropriate 4xx status.
 */
public class PaymentRejectedException extends PayLinkException {

  public PaymentRejectedException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }
}
