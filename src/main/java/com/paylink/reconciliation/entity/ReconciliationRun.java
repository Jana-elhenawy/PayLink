package com.paylink.reconciliation.entity;

import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.ReconciliationStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Audit record of one nightly comparison between a biller settlement report and PayLink. */
@Entity
@Table(name = "reconciliation_runs")
public class ReconciliationRun {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(
      name = "biller_code",
      nullable = false,
      length = 50,
      updatable = false,
      columnDefinition = "varchar(50)")
  private String billerCode;

  @Column(name = "settlement_date", nullable = false, updatable = false)
  private LocalDate settlementDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 40, columnDefinition = "varchar(40)")
  private ReconciliationStatus status;

  @Column(name = "started_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant startedAt;

  @Column(name = "completed_at", columnDefinition = "datetime2")
  private Instant completedAt;

  @Column(name = "biller_item_count", nullable = false)
  private int billerItemCount;

  @Column(name = "paylink_payment_count", nullable = false)
  private int paylinkPaymentCount;

  @Column(name = "matched_count", nullable = false)
  private int matchedCount;

  @Column(name = "discrepancy_count", nullable = false)
  private int discrepancyCount;

  @Column(name = "critical_discrepancy_count", nullable = false)
  private int criticalDiscrepancyCount;

  @OneToMany(mappedBy = "run", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("id ASC")
  private List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();

  protected ReconciliationRun() {}

  private ReconciliationRun(String billerCode, LocalDate settlementDate, Instant startedAt) {
    this.billerCode = Objects.requireNonNull(billerCode, "billerCode must not be null");
    this.settlementDate = Objects.requireNonNull(settlementDate, "settlementDate must not be null");
    this.startedAt = Objects.requireNonNull(startedAt, "startedAt must not be null");
    this.status = ReconciliationStatus.COMPLETED;
  }

  /** Starts a new in-progress run for a biller and settlement date. */
  public static ReconciliationRun start(
      String billerCode, LocalDate settlementDate, Instant startedAt) {
    return new ReconciliationRun(billerCode, settlementDate, startedAt);
  }

  /** Attaches a detected discrepancy; it is persisted together with the run. */
  public void addDiscrepancy(ReconciliationDiscrepancy discrepancy) {
    Objects.requireNonNull(discrepancy, "discrepancy must not be null");
    discrepancies.add(discrepancy);
  }

  /** Finishes the run, deriving discrepancy counts and the final status. */
  public void complete(
      int billerItemCount, int paylinkPaymentCount, int matchedCount, Instant completedAt) {
    this.billerItemCount = billerItemCount;
    this.paylinkPaymentCount = paylinkPaymentCount;
    this.matchedCount = matchedCount;
    this.discrepancyCount = discrepancies.size();
    this.criticalDiscrepancyCount =
        (int)
            discrepancies.stream()
                .filter(discrepancy -> discrepancy.getSeverity() == DiscrepancySeverity.CRITICAL)
                .count();
    this.status =
        discrepancyCount == 0
            ? ReconciliationStatus.COMPLETED
            : ReconciliationStatus.COMPLETED_WITH_DISCREPANCIES;
    this.completedAt = Objects.requireNonNull(completedAt, "completedAt must not be null");
  }

  public Integer getId() {
    return id;
  }

  public String getBillerCode() {
    return billerCode;
  }

  public LocalDate getSettlementDate() {
    return settlementDate;
  }

  public ReconciliationStatus getStatus() {
    return status;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }

  public int getBillerItemCount() {
    return billerItemCount;
  }

  public int getPaylinkPaymentCount() {
    return paylinkPaymentCount;
  }

  public int getMatchedCount() {
    return matchedCount;
  }

  public int getDiscrepancyCount() {
    return discrepancyCount;
  }

  public int getCriticalDiscrepancyCount() {
    return criticalDiscrepancyCount;
  }

  public List<ReconciliationDiscrepancy> getDiscrepancies() {
    return Collections.unmodifiableList(discrepancies);
  }
}
