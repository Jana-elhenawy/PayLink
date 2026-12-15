package com.paylink.common.security;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when an authenticated caller lacks the required role or ownership for an operation. */
public class AccessDeniedException extends PayLinkException {

  public AccessDeniedException(String message) {
    super("ACCESS_DENIED", message, HttpStatus.FORBIDDEN);
  }
}
