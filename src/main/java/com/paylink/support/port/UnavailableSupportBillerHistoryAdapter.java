package com.paylink.support.port;

import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;

/**
 * Fallback {@link SupportBillerHistoryPort} returning empty biller/callback/retry sections when the
 * biller/recovery modules are not yet present on the branch.
 */
@Component
@Fallback
public class UnavailableSupportBillerHistoryAdapter implements SupportBillerHistoryPort {

  @Override
  public BillerHistorySnapshot findByPaymentReference(String paymentReference) {
    return BillerHistorySnapshot.empty();
  }
}
