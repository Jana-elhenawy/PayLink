package com.paylink.topup.port;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Default stub for simulated card top-ups (AMB-04). Declines tokens starting with {@code
 * tok_decline} or equal to {@code DECLINE}; approves all other non-blank test tokens.
 */
@Component
public class StubSimulatedCardGatewayAdapter implements SimulatedCardGatewayPort {

  @Override
  public boolean authorize(String cardToken, BigDecimal amount) {
    if (cardToken == null || cardToken.isBlank()) {
      return false;
    }
    String normalized = cardToken.trim();
    return !normalized.startsWith("tok_decline") && !"DECLINE".equalsIgnoreCase(normalized);
  }
}
