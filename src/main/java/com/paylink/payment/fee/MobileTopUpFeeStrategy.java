package com.paylink.payment.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** Mobile top-up fee is 1.5% of the bill amount, with a 1.00 EGP minimum. */
@Component
public class MobileTopUpFeeStrategy implements FeeStrategy {

  private static final BigDecimal RATE = new BigDecimal("0.015");
  private static final BigDecimal MINIMUM_FEE = new BigDecimal("1.00");

  @Override
  public BillerCategory category() {
    return BillerCategory.MOBILE_TOPUP;
  }

  @Override
  public BigDecimal calculateFee(BigDecimal billAmount) {
    BigDecimal percentageFee = billAmount.multiply(RATE).setScale(2, RoundingMode.HALF_UP);
    return percentageFee.max(MINIMUM_FEE).setScale(2, RoundingMode.HALF_UP);
  }
}
