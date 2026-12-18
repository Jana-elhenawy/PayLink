package com.paylink.payment.refund.repository;

import com.paylink.payment.refund.entity.RefundRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for {@link RefundRecord} entities. */
public interface RefundRecordRepository extends JpaRepository<RefundRecord, Integer> {

  Optional<RefundRecord> findByPaymentId(Integer paymentId);
}
