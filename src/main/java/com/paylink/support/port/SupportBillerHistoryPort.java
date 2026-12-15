package com.paylink.support.port;

import com.paylink.support.dto.SupportBillerResponseDto;
import com.paylink.support.dto.SupportCallbackDto;
import com.paylink.support.dto.SupportRetryAttemptDto;
import java.util.List;

/**
 * Read-only port for retrieving biller responses, callbacks, and re-query retry attempts for a
 * payment reference.
 */
public interface SupportBillerHistoryPort {

  BillerHistorySnapshot findByPaymentReference(String paymentReference);

  record BillerHistorySnapshot(
      List<SupportBillerResponseDto> billerResponses,
      List<SupportCallbackDto> callbacks,
      List<SupportRetryAttemptDto> retryAttempts) {

    public static BillerHistorySnapshot empty() {
      return new BillerHistorySnapshot(List.of(), List.of(), List.of());
    }
  }
}
