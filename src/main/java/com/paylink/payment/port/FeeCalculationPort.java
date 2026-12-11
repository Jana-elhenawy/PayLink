package com.paylink.payment.port;

import java.math.BigDecimal;

/**
 * Boundary interface for service-fee calculation.
 *
 * <p>Stubbed to {@code 0.00} in Part 1 so Part 2 can plug in strategy implementations cleanly.
 */
public interface FeeCalculationPort {

  BigDecimal calculateFee(String billerCode, String serviceCode, BigDecimal billAmount);
}
