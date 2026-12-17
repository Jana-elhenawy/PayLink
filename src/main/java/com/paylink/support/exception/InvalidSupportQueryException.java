package com.paylink.support.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when support payment search or lookup receives invalid query parameters. */
public class InvalidSupportQueryException extends PayLinkException {

  public InvalidSupportQueryException(String message) {
    super("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
