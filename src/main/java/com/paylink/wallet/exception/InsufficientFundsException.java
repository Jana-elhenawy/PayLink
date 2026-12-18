package com.paylink.wallet.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a wallet or agent wallet lacks sufficient available funds (AC-04.4, AC-05.5). */
public class InsufficientFundsException extends PayLinkException {

  public InsufficientFundsException(String code, String message) {
    super(code, message, HttpStatus.UNPROCESSABLE_ENTITY);
  }

  public static InsufficientFundsException wallet() {
    return new InsufficientFundsException(
        "INSUFFICIENT_FUNDS", "Available wallet balance is insufficient");
  }

  public static InsufficientFundsException agent() {
    return new InsufficientFundsException(
        "INSUFFICIENT_AGENT_FUNDS", "Agent available balance is insufficient for cash top-up");
  }
}
