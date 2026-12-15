package com.paylink.payment.service;

import com.paylink.payment.port.FeeCalculationPort;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Part 1 test double retained so the original payment-core flow tests continue to assert the
 * historical zero-fee behavior. Production fee calculation is provided by {@link
 * com.paylink.payment.fee.ServiceFeeCalculationService}.
 */
public class StubFeeCalculationAdapter implements FeeCalculationPort {

  private static final BigDecimal ZERO_FEE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

  @Override
  public BigDecimal calculateFee(String billerCode, String serviceCode, BigDecimal billAmount) {
    return ZERO_FEE;
  }
}
