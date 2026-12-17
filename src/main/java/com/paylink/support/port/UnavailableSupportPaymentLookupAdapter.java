package com.paylink.support.port;

import com.paylink.support.dto.SupportPaymentSummaryDto;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Fallback {@link SupportPaymentLookupPort} used when the payment module is not yet present on the
 * branch. Registered via {@link com.paylink.support.config.SupportConfig}.
 */
public class UnavailableSupportPaymentLookupAdapter implements SupportPaymentLookupPort {

  private static final Logger log =
      LoggerFactory.getLogger(UnavailableSupportPaymentLookupAdapter.class);

  @Override
  public Optional<SupportPaymentDetails> findByReference(String paymentReference) {
    log.warn(
        "SupportPaymentLookupPort fallback active; payment module adapter is not wired for reference={}",
        paymentReference);
    return Optional.empty();
  }

  @Override
  public Page<SupportPaymentSummaryDto> search(
      String status, Integer userId, Instant from, Instant to, Pageable pageable) {
    log.warn("SupportPaymentLookupPort fallback active; returning empty search page");
    return Page.empty(pageable);
  }
}
