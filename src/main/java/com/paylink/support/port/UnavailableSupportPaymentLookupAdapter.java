package com.paylink.support.port;

import com.paylink.support.dto.SupportPaymentSummaryDto;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Fallback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * Fallback {@link SupportPaymentLookupPort} used when the payment module is not yet present on the
 * branch.
 */
@Component
@Fallback
public class UnavailableSupportPaymentLookupAdapter implements SupportPaymentLookupPort {

  @Override
  public Optional<SupportPaymentDetails> findByReference(String paymentReference) {
    return Optional.empty();
  }

  @Override
  public Page<SupportPaymentSummaryDto> search(
      String status, Integer userId, Instant from, Instant to, Pageable pageable) {
    return Page.empty(pageable);
  }
}
