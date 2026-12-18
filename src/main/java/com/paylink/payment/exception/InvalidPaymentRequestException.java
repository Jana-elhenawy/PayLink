package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when a payment or inquiry request violates input rules. */
public class InvalidPaymentRequestException extends PayLinkException {

  public InvalidPaymentRequestException(String message) {
    super("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
