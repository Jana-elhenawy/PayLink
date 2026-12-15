package com.paylink.payment.refund.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Durable record that held funds for a payment were released exactly once.
 *
 * <p>The unique {@code payment_id} constraint is the database-level idempotency guarantee behind
 * {@code RefundService}; a duplicate refund request returns the existing record instead of
 * releasing the hold again.
 */
@Entity
@Table(
    name = "refund_records",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_refund_records_payment", columnNames = "payment_id")
    })
public class RefundRecord {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Integer paymentId;

  @Column(
      name = "payment_reference",
      nullable = false,
      length = 64,
      updatable = false,
      columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(name = "amount", nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(
      name = "reason",
      nullable = false,
      length = 255,
      updatable = false,
      columnDefinition = "varchar(255)")
  private String reason;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "status",
      nullable = false,
      length = 30,
      updatable = false,
      columnDefinition = "varchar(30)")
  private RefundStatus status;

  @Column(name = "refunded_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant refundedAt;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  protected RefundRecord() {}

  private RefundRecord(
      Integer paymentId,
      String paymentReference,
      BigDecimal amount,
      String reason,
      Instant refundedAt) {
    this.paymentId = Objects.requireNonNull(paymentId, "paymentId must not be null");
    this.paymentReference =
        Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    this.amount = Objects.requireNonNull(amount, "amount must not be null");
    this.reason = reason == null || reason.isBlank() ? "REFUND_REQUESTED" : reason.trim();
    this.status = RefundStatus.COMPLETED;
    this.refundedAt = Objects.requireNonNull(refundedAt, "refundedAt must not be null");
    this.createdAt = refundedAt;
  }

  /** Creates a completed refund record for a released hold. */
  public static RefundRecord create(
      Integer paymentId,
      String paymentReference,
      BigDecimal amount,
      String reason,
      Instant refundedAt) {
    return new RefundRecord(paymentId, paymentReference, amount, reason, refundedAt);
  }

  public Integer getId() {
    return id;
  }

  public Integer getPaymentId() {
    return paymentId;
  }

  public String getPaymentReference() {
    return paymentReference;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getReason() {
    return reason;
  }

  public RefundStatus getStatus() {
    return status;
  }

  public Instant getRefundedAt() {
    return refundedAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
