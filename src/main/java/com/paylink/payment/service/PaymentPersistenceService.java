package com.paylink.payment.service;

import com.paylink.payment.model.Payment;
import com.paylink.payment.repository.PaymentRepository;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolates transactional database boundaries so concurrent idempotency collisions and short-lived
 * state transition commits do not hold database locks across external biller calls.
 */
@Service
public class PaymentPersistenceService {

  private final PaymentRepository paymentRepository;

  public PaymentPersistenceService(PaymentRepository paymentRepository) {
    this.paymentRepository = paymentRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Payment createInitiatedPayment(Payment payment) {
    return paymentRepository.saveAndFlush(payment);
  }

  @Transactional
  public Payment save(Payment payment) {
    return paymentRepository.save(payment);
  }

  @Transactional(readOnly = true)
  public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
    return paymentRepository.findByIdempotencyKey(idempotencyKey);
  }

  @Transactional
  public <T> T executeInTransaction(Supplier<T> action) {
    return action.get();
  }
}
