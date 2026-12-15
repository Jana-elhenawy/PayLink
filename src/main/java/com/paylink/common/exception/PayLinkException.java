package com.paylink.common.exception;

import org.springframework.http.HttpStatus;

/** Base domain exception carrying an API error code and HTTP status mapping. */
public abstract class PayLinkException extends RuntimeException {

  private final String code;
  private final HttpStatus status;

  protected PayLinkException(String code, String message, HttpStatus status) {
    super(message);
    this.code = code;
    this.status = status;
  }

  public String getCode() {
    return code;
  }

  public HttpStatus getStatus() {
    return status;
  }
}
