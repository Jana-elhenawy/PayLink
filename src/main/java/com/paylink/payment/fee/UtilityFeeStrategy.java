package com.paylink.payment.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** Electricity and water bills use a fixed 2.50 EGP service fee. */
@Component
public class UtilityFeeStrategy implements FeeStrategy {

  private static final BigDecimal FIXED_FEE = new BigDecimal("2.50");

  @Override
  public BillerCategory category() {
    return BillerCategory.UTILITY;
  }

  @Override
  public BigDecimal calculateFee(BigDecimal billAmount) {
    return FIXED_FEE.setScale(2, RoundingMode.HALF_UP);
  }
}
