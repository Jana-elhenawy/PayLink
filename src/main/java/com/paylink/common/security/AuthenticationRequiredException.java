package com.paylink.common.security;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a protected endpoint is called without valid authentication credentials. */
public class AuthenticationRequiredException extends PayLinkException {

  public AuthenticationRequiredException(String message) {
    super("AUTHENTICATION_REQUIRED", message, HttpStatus.UNAUTHORIZED);
  }
}
