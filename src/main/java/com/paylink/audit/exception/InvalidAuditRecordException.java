package com.paylink.audit.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when an audit record is missing required fields such as who, action, or reason. */
public class InvalidAuditRecordException extends PayLinkException {

  public InvalidAuditRecordException(String message) {
    super("INVALID_AUDIT_RECORD", message, HttpStatus.BAD_REQUEST);
  }
}
