package com.paylink.payment.repository;

import com.paylink.payment.model.Payment;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for {@link Payment} aggregates. */
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

  Optional<Payment> findByReference(String reference);

  Optional<Payment> findByIdempotencyKey(String idempotencyKey);
}
