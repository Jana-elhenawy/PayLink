package com.paylink.payment.fee;

import java.math.BigDecimal;

/** Strategy contract for one biller-category service-fee rule. */
public interface FeeStrategy {

  BillerCategory category();

  BigDecimal calculateFee(BigDecimal billAmount);
}
