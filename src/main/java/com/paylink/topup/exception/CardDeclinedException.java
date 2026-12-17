package com.paylink.topup.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when the simulated card gateway declines a top-up token (AC-04.2). */
public class CardDeclinedException extends PayLinkException {

  public CardDeclinedException() {
    super(
        "CARD_DECLINED",
        "Simulated card top-up was declined by the gateway",
        HttpStatus.UNPROCESSABLE_ENTITY);
  }
}
