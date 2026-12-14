package com.paylink.payment.fraud;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable input for one pass of the pre-payment validation chain. */
public record PaymentValidationContext(Integer userId, Integer walletId, BigDecimal billAmount) {

  public PaymentValidationContext {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(walletId, "walletId must not be null");
    Objects.requireNonNull(billAmount, "billAmount must not be null");
  }
}
