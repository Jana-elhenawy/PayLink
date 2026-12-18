package com.paylink.wallet.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when an idempotency key is missing or reused with a different request payload. */
public class IdempotencyException extends PayLinkException {

  private IdempotencyException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }

  public static IdempotencyException keyRequired() {
    return new IdempotencyException(
        "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required", HttpStatus.BAD_REQUEST);
  }

  public static IdempotencyException operationIdRequired() {
    return new IdempotencyException(
        "OPERATION_ID_REQUIRED", "operationId is required", HttpStatus.BAD_REQUEST);
  }

  public static IdempotencyException payloadMismatch() {
    return new IdempotencyException(
        "IDEMPOTENCY_CONFLICT",
        "Idempotency key already used with a different request payload",
        HttpStatus.CONFLICT);
  }
}
