package com.paylink.support.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a support payment lookup cannot find the requested payment reference (AC-20.3). */
public class PaymentNotFoundException extends PayLinkException {

  public PaymentNotFoundException(String paymentReference) {
    super("PAYMENT_NOT_FOUND", "Payment not found: " + paymentReference, HttpStatus.NOT_FOUND);
  }
}
