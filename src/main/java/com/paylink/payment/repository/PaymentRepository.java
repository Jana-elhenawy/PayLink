package com.paylink.payment.repository;

import com.paylink.payment.model.Payment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence repository for {@link Payment} aggregates. */
public interface PaymentRepository extends JpaRepository<Payment, Integer> {

  Optional<Payment> findByReference(String reference);

  /** Serializes callback processing for the same payment reference. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.reference = :reference")
  Optional<Payment> findByReferenceForUpdate(@Param("reference") String reference);

  Optional<Payment> findByIdempotencyKey(String idempotencyKey);

  long countByUserIdAndCreatedAtAfter(Integer userId, Instant since);
}
