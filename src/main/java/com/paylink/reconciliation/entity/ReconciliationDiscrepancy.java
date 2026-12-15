package com.paylink.reconciliation.entity;

import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * One mismatch recorded by a reconciliation run.
 *
 * <p>Discrepancies are informational: they never mutate payment state, so a biller-paid/PayLink-
 * failed mismatch is preserved for manual investigation instead of being silently corrected.
 */
@Entity
@Table(name = "reconciliation_discrepancies")
public class ReconciliationDiscrepancy {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "run_id", nullable = false, updatable = false)
  private ReconciliationRun run;

  @Column(name = "payment_id", updatable = false)
  private Integer paymentId;

  @Column(
      name = "payment_reference",
      length = 64,
      updatable = false,
      columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(
      name = "biller_transaction_id",
      length = 100,
      updatable = false,
      columnDefinition = "varchar(100)")
  private String billerTransactionId;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "discrepancy_type",
      nullable = false,
      length = 50,
      updatable = false,
      columnDefinition = "varchar(50)")
  private DiscrepancyType discrepancyType;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "severity",
      nullable = false,
      length = 20,
      updatable = false,
      columnDefinition = "varchar(20)")
  private DiscrepancySeverity severity;

  @Column(name = "biller_status", length = 30, updatable = false, columnDefinition = "varchar(30)")
  private String billerStatus;

  @Column(name = "paylink_status", length = 30, updatable = false, columnDefinition = "varchar(30)")
  private String paylinkStatus;

  @Column(name = "biller_amount", precision = 18, scale = 2, updatable = false)
  private BigDecimal billerAmount;

  @Column(name = "paylink_amount", precision = 18, scale = 2, updatable = false)
  private BigDecimal paylinkAmount;

  @Column(name = "details", length = 500, updatable = false, columnDefinition = "varchar(500)")
  private String details;

  @Column(name = "resolved", nullable = false)
  private boolean resolved;

  @Column(name = "detected_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant detectedAt;

  protected ReconciliationDiscrepancy() {}

  private ReconciliationDiscrepancy(
      ReconciliationRun run,
      Integer paymentId,
      String paymentReference,
      String billerTransactionId,
      DiscrepancyType discrepancyType,
      String billerStatus,
      String paylinkStatus,
      BigDecimal billerAmount,
      BigDecimal paylinkAmount,
      String details,
      Instant detectedAt) {
    this.run = Objects.requireNonNull(run, "run must not be null");
    this.discrepancyType =
        Objects.requireNonNull(discrepancyType, "discrepancyType must not be null");
    this.severity = discrepancyType.severity();
    this.paymentId = paymentId;
    this.paymentReference = paymentReference;
    this.billerTransactionId = billerTransactionId;
    this.billerStatus = billerStatus;
    this.paylinkStatus = paylinkStatus;
    this.billerAmount = billerAmount;
    this.paylinkAmount = paylinkAmount;
    this.details = details;
    this.resolved = false;
    this.detectedAt = Objects.requireNonNull(detectedAt, "detectedAt must not be null");
  }

  /** Creates a discrepancy attached to the supplied run. */
  public static ReconciliationDiscrepancy create(
      ReconciliationRun run,
      Integer paymentId,
      String paymentReference,
      String billerTransactionId,
      DiscrepancyType discrepancyType,
      String billerStatus,
      String paylinkStatus,
      BigDecimal billerAmount,
      BigDecimal paylinkAmount,
      String details,
      Instant detectedAt) {
    return new ReconciliationDiscrepancy(
        run,
        paymentId,
        paymentReference,
        billerTransactionId,
        discrepancyType,
        billerStatus,
        paylinkStatus,
        billerAmount,
        paylinkAmount,
        details,
        detectedAt);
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

  public String getBillerTransactionId() {
    return billerTransactionId;
  }

  public DiscrepancyType getDiscrepancyType() {
    return discrepancyType;
  }

  public DiscrepancySeverity getSeverity() {
    return severity;
  }

  public String getBillerStatus() {
    return billerStatus;
  }

  public String getPaylinkStatus() {
    return paylinkStatus;
  }

  public BigDecimal getBillerAmount() {
    return billerAmount;
  }

  public BigDecimal getPaylinkAmount() {
    return paylinkAmount;
  }

  public String getDetails() {
    return details;
  }

  public boolean isResolved() {
    return resolved;
  }

  public Instant getDetectedAt() {
    return detectedAt;
  }
}
