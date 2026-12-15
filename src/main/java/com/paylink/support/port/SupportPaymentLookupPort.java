package com.paylink.support.port;

import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.dto.SupportStateTransitionDto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Read-only port for querying payment details, state transitions, and paged searches from the
 * payment module without coupling to its internal entities.
 */
public interface SupportPaymentLookupPort {

  Optional<SupportPaymentDetails> findByReference(String paymentReference);

  Page<SupportPaymentSummaryDto> search(
      String status, Integer userId, Instant from, Instant to, Pageable pageable);

  /** Payment core snapshot and state transition list returned by the payment module. */
  record SupportPaymentDetails(
      Integer paymentId,
      String paymentReference,
      Integer customerId,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal amount,
      BigDecimal fee,
      BigDecimal total,
      String state,
      String rejectionReason,
      Integer agentId,
      String terminalId,
      Instant createdAt,
      Instant updatedAt,
      List<SupportStateTransitionDto> stateTransitions) {}
}
