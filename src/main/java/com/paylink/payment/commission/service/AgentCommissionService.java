package com.paylink.payment.commission.service;

import com.paylink.payment.commission.entity.AgentCommission;
import com.paylink.payment.commission.repository.AgentCommissionRepository;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.WalletPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credits the 40% agent commission when an agent-initiated payment reaches {@code COMPLETED}.
 *
 * <p>Commission is only created for a positive service fee, so promotional zero-fee payments never
 * produce a commission record or wallet credit.
 */
@Service
public class AgentCommissionService {

  private static final BigDecimal COMMISSION_RATE = new BigDecimal("0.40");
  private static final BigDecimal ZERO = new BigDecimal("0.00");

  private final AgentCommissionRepository agentCommissionRepository;
  private final WalletPort walletPort;

  public AgentCommissionService(
      AgentCommissionRepository agentCommissionRepository, WalletPort walletPort) {
    this.agentCommissionRepository = agentCommissionRepository;
    this.walletPort = walletPort;
  }

  @Transactional
  public Optional<AgentCommission> creditOnCompletion(Payment payment) {
    if (payment == null
        || payment.getId() == null
        || payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getAgentId() == null) {
      return Optional.empty();
    }

    BigDecimal serviceFee = payment.getFeeAmount() == null ? ZERO : payment.getFeeAmount();
    BigDecimal commissionAmount =
        serviceFee.multiply(COMMISSION_RATE).setScale(2, RoundingMode.HALF_UP);
    if (commissionAmount.compareTo(ZERO) <= 0) {
      return Optional.empty();
    }
    if (agentCommissionRepository.existsByPaymentId(payment.getId())) {
      return Optional.empty();
    }

    AgentCommission commission =
        AgentCommission.create(
            payment.getId(),
            payment.getAgentId(),
            payment.getAgentWalletId(),
            serviceFee,
            commissionAmount);
    AgentCommission saved = agentCommissionRepository.save(commission);

    if (payment.getAgentWalletId() != null) {
      walletPort.creditAgentCommission(
          payment.getAgentWalletId(), payment.getId(), commissionAmount);
    }
    return Optional.of(saved);
  }
}
