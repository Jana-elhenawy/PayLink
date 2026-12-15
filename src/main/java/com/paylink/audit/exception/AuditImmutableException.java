package com.paylink.audit.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when any code path attempts to update or delete an immutable audit record (AC-25.3). */
public class AuditImmutableException extends PayLinkException {

  public AuditImmutableException(String message) {
    super("AUDIT_IMMUTABLE", message, HttpStatus.FORBIDDEN);
  }
}
