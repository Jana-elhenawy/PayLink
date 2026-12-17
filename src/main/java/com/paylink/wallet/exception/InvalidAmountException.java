package com.paylink.wallet.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when an amount is null, non-positive, or has more than 2 decimal places (AC-04.5). */
public class InvalidAmountException extends PayLinkException {

  public InvalidAmountException(String message) {
    super("INVALID_AMOUNT", message, HttpStatus.BAD_REQUEST);
  }
}
