package com.paylink.payment.port;

import java.util.Optional;

/** Payment-owned seam used by callback handling to reject references that cannot be acted upon. */
public interface PaymentCallbackStateLookup {

  Optional<PaymentStateSnapshot> findByReference(String paymentReference);

  /**
   * @param status the payment lifecycle status name
   * @param finalState whether the payment has already reached a state that must not be overwritten
   */
  record PaymentStateSnapshot(String status, boolean finalState) {}
}
