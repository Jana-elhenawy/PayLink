package com.paylink.biller.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Callback authentication or validation error. */
public class CallbackException extends PayLinkException {

  public CallbackException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }

  public static CallbackException unauthenticated() {
    return new CallbackException(
        "CALLBACK_UNAUTHENTICATED", "Callback authentication failed", HttpStatus.UNAUTHORIZED);
  }

  public static CallbackException invalid(String message) {
    return new CallbackException("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
