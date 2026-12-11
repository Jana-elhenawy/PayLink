package com.paylink.payment.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Thrown when a payment creation request does not provide a mandatory idempotency key. */
public class IdempotencyKeyRequiredException extends PayLinkException {

  public IdempotencyKeyRequiredException() {
    super("IDEMPOTENCY_KEY_REQUIRED", "An idempotency key is required.", HttpStatus.BAD_REQUEST);
  }
}
