package com.paylink.payment.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** Internet bills use 2.00 EGP up to 200.00 EGP and 4.00 EGP above that threshold. */
@Component
public class InternetFeeStrategy implements FeeStrategy {

  private static final BigDecimal THRESHOLD = new BigDecimal("200.00");
  private static final BigDecimal LOWER_TIER_FEE = new BigDecimal("2.00");
  private static final BigDecimal HIGHER_TIER_FEE = new BigDecimal("4.00");

  @Override
  public BillerCategory category() {
    return BillerCategory.INTERNET;
  }

  @Override
  public BigDecimal calculateFee(BigDecimal billAmount) {
    BigDecimal fee = billAmount.compareTo(THRESHOLD) <= 0 ? LOWER_TIER_FEE : HIGHER_TIER_FEE;
    return fee.setScale(2, RoundingMode.HALF_UP);
  }
}
