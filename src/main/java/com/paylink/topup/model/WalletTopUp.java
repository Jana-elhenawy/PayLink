package com.paylink.topup.model;

import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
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
import java.time.LocalDateTime;
import java.util.UUID;

/** Persistent top-up record supporting idempotency and audit traceability (US-04, AC-04.6). */
@Entity
@Table(name = "wallet_top_ups")
public class WalletTopUp {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "top_up_id", nullable = false)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "wallet_id", nullable = false)
  private Wallet wallet;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "initiated_by_user_id", nullable = false)
  private UserAccount initiatedBy;

  @Enumerated(EnumType.STRING)
  @Column(name = "method", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private TopUpMethod method;

  @Column(name = "amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal amount;

  @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
  private String currencyCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private TopUpStatus status;

  @Column(
      name = "idempotency_key",
      nullable = false,
      length = 100,
      columnDefinition = "varchar(100)")
  private String idempotencyKey;

  @Column(name = "request_hash", nullable = false, length = 64, columnDefinition = "varchar(64)")
  private String requestHash;

  @Column(name = "operation_id")
  private UUID operationId;

  @Column(name = "audit_record_id")
  private Integer auditRecordId;

  @Column(name = "failure_reason", length = 64, columnDefinition = "varchar(64)")
  private String failureReason;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime createdAt;

  protected WalletTopUp() {}

  public static WalletTopUp approved(
      Wallet wallet,
      UserAccount initiatedBy,
      TopUpMethod method,
      BigDecimal amount,
      String idempotencyKey,
      String requestHash,
      UUID operationId,
      Integer auditRecordId,
      LocalDateTime now) {
    WalletTopUp topUp = new WalletTopUp();
    topUp.wallet = wallet;
    topUp.initiatedBy = initiatedBy;
    topUp.method = method;
    topUp.amount = amount;
    topUp.currencyCode = "EGP";
    topUp.status = TopUpStatus.APPROVED;
    topUp.idempotencyKey = idempotencyKey;
    topUp.requestHash = requestHash;
    topUp.operationId = operationId;
    topUp.auditRecordId = auditRecordId;
    topUp.createdAt = now;
    return topUp;
  }

  public static WalletTopUp declined(
      Wallet wallet,
      UserAccount initiatedBy,
      TopUpMethod method,
      BigDecimal amount,
      String idempotencyKey,
      String requestHash,
      String failureReason,
      LocalDateTime now) {
    WalletTopUp topUp = new WalletTopUp();
    topUp.wallet = wallet;
    topUp.initiatedBy = initiatedBy;
    topUp.method = method;
    topUp.amount = amount;
    topUp.currencyCode = "EGP";
    topUp.status = TopUpStatus.DECLINED;
    topUp.idempotencyKey = idempotencyKey;
    topUp.requestHash = requestHash;
    topUp.failureReason = failureReason;
    topUp.createdAt = now;
    return topUp;
  }

  public Integer getId() {
    return id;
  }

  public Wallet getWallet() {
    return wallet;
  }

  public UserAccount getInitiatedBy() {
    return initiatedBy;
  }

  public TopUpMethod getMethod() {
    return method;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrencyCode() {
    return currencyCode;
  }

  public TopUpStatus getStatus() {
    return status;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public String getRequestHash() {
    return requestHash;
  }

  public UUID getOperationId() {
    return operationId;
  }

  public Integer getAuditRecordId() {
    return auditRecordId;
  }

  public String getFailureReason() {
    return failureReason;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
