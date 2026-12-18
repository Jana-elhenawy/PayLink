
package com.paylink.payment.repository;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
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

  /** Returns {@code UNKNOWN} payments whose next recovery check is due. */
  @Query(
      "select p from Payment p "
          + "where p.status = :status "
          + "and p.reconciliationRequired = false "
          + "and p.nextRetryAt is not null "
          + "and p.nextRetryAt <= :now "
          + "order by p.nextRetryAt asc")
  List<Payment> findRecoverablePayments(
      @Param("status") PaymentStatus status, @Param("now") Instant now);

  /** Returns the PayLink payments created for a biller within a settlement window. */
  @Query(
      "select p from Payment p "
          + "where p.billerCode = :billerCode "
          + "and p.createdAt >= :from "
          + "and p.createdAt < :to "
          + "order by p.createdAt asc")
  List<Payment> findForBillerBetween(
      @Param("billerCode") String billerCode, @Param("from") Instant from, @Param("to") Instant to);
}
