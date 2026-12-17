package com.paylink.wallet.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a hold cannot transition from its current status or does not exist. */
public class InvalidHoldStateException extends PayLinkException {

  public InvalidHoldStateException(String message) {
    super("INVALID_HOLD_STATE", message, HttpStatus.CONFLICT);
  }
}
