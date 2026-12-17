package com.paylink.topup.port;

import java.math.BigDecimal;

/** Simulated card payment gateway boundary (US-04, AMB-04). */
public interface SimulatedCardGatewayPort {

  boolean authorize(String cardToken, BigDecimal amount);
}
