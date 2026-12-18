package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when a payment cannot be found by ID or reference. */
public class PaymentNotFoundException extends PayLinkException {

  public PaymentNotFoundException(String identifier) {
    super("PAYMENT_NOT_FOUND", "Payment not found: " + identifier, HttpStatus.NOT_FOUND);
  }
}
