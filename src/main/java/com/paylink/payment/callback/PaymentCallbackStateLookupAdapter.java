package com.paylink.payment.callback;

import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.PaymentCallbackStateLookup;
import com.paylink.payment.repository.PaymentRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Exposes payment state to callback handling without leaking payment implementation packages. */
@Component
public class PaymentCallbackStateLookupAdapter implements PaymentCallbackStateLookup {

  private final PaymentRepository paymentRepository;

  public PaymentCallbackStateLookupAdapter(PaymentRepository paymentRepository) {
    this.paymentRepository = paymentRepository;
  }

  @Override
  public Optional<PaymentStateSnapshot> findByReference(String paymentReference) {
    return paymentRepository
        .findByReference(paymentReference)
        .map(
            payment -> {
              PaymentStatus status = payment.getStatus();
              boolean finalState = status.isTerminal() || status == PaymentStatus.FAILED;
              return new PaymentStateSnapshot(status.name(), finalState);
            });
  }
}
