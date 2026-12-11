package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when an idempotency key is reused with a different request payload. */
public class IdempotencyKeyReusedException extends PayLinkException {

  public IdempotencyKeyReusedException(String idempotencyKey) {
    super(
        "IDEMPOTENCY_KEY_REUSED",
        "Idempotency key '" + idempotencyKey + "' was already used with a different payload.",
        HttpStatus.CONFLICT);
  }
}
