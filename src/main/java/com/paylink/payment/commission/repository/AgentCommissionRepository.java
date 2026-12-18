package com.paylink.payment.commission.repository;

import com.paylink.payment.commission.entity.AgentCommission;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for agent commissions. */
public interface AgentCommissionRepository extends JpaRepository<AgentCommission, Integer> {

  boolean existsByPaymentId(Integer paymentId);

  Optional<AgentCommission> findByPaymentId(Integer paymentId);
}
