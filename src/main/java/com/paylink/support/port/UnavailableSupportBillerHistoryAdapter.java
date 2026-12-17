package com.paylink.support.port;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback {@link SupportBillerHistoryPort} returning empty biller/callback/retry sections when the
 * biller/recovery modules are not yet present on the branch. Registered via {@link
 * com.paylink.support.config.SupportConfig}.
 */
public class UnavailableSupportBillerHistoryAdapter implements SupportBillerHistoryPort {

  private static final Logger log =
      LoggerFactory.getLogger(UnavailableSupportBillerHistoryAdapter.class);

  @Override
  public BillerHistorySnapshot findByPaymentReference(String paymentReference) {
    log.warn(
        "SupportBillerHistoryPort fallback active; biller/recovery adapter is not wired for reference={}",
        paymentReference);
    return BillerHistorySnapshot.empty();
  }
}
