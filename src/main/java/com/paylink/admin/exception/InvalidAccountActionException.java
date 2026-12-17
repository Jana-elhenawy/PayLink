package com.paylink.admin.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a block/unblock request fails validation (e.g. missing reason). */
public class InvalidAccountActionException extends PayLinkException {

  public InvalidAccountActionException(String message) {
    super("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
