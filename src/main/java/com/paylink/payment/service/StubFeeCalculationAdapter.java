package com.paylink.payment.service;

import com.paylink.payment.port.FeeCalculationPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/** Part 1 fee stub returning {@code 0.00} until Part 2 fee strategies are introduced. */
@Component
@ConditionalOnMissingBean(
    value = FeeCalculationPort.class,
    ignored = StubFeeCalculationAdapter.class)
public class StubFeeCalculationAdapter implements FeeCalculationPort {

  private static final BigDecimal ZERO_FEE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

  @Override
  public BigDecimal calculateFee(String billerCode, String serviceCode, BigDecimal billAmount) {
    return ZERO_FEE;
  }
}
