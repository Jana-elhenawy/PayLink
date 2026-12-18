package com.paylink.payment.commission.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** Commission earned by an agent for a completed payment. */
@Entity
@Table(
    name = "agent_commissions",
    uniqueConstraints =
        @UniqueConstraint(name = "uk_agent_commissions_payment", columnNames = "payment_id"))
public class AgentCommission {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Integer paymentId;

  @Column(name = "agent_id", nullable = false, updatable = false)
  private Integer agentId;

  @Column(name = "agent_wallet_id", updatable = false)
  private Integer agentWalletId;

  @Column(name = "service_fee_amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal serviceFeeAmount;

  @Column(name = "commission_amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal commissionAmount;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  protected AgentCommission() {}

  private AgentCommission(
      Integer paymentId,
      Integer agentId,
      Integer agentWalletId,
      BigDecimal serviceFeeAmount,
      BigDecimal commissionAmount,
      Instant now) {
    this.paymentId = paymentId;
    this.agentId = agentId;
    this.agentWalletId = agentWalletId;
    this.serviceFeeAmount = serviceFeeAmount.setScale(2, RoundingMode.HALF_UP);
    this.commissionAmount = commissionAmount.setScale(2, RoundingMode.HALF_UP);
    this.createdAt = now;
  }

  public static AgentCommission create(
      Integer paymentId,
      Integer agentId,
      Integer agentWalletId,
      BigDecimal serviceFeeAmount,
      BigDecimal commissionAmount) {
    if (paymentId == null) {
      throw new IllegalArgumentException("paymentId must not be null");
    }
    if (agentId == null) {
      throw new IllegalArgumentException("agentId must not be null");
    }
    if (serviceFeeAmount == null || commissionAmount == null) {
      throw new IllegalArgumentException("Commission amounts must not be null");
    }
    return new AgentCommission(
        paymentId, agentId, agentWalletId, serviceFeeAmount, commissionAmount, Instant.now());
  }

  public Integer getId() {
    return id;
  }

  public Integer getPaymentId() {
    return paymentId;
  }

  public Integer getAgentId() {
    return agentId;
  }

  public Integer getAgentWalletId() {
    return agentWalletId;
  }

  public BigDecimal getServiceFeeAmount() {
    return serviceFeeAmount;
  }

  public BigDecimal getCommissionAmount() {
    return commissionAmount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
