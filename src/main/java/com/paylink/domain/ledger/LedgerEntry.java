package com.paylink.domain.ledger;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "ledger_entries")
@Immutable
public class LedgerEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "ledger_entry_id", nullable = false)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "wallet_id")
  private Wallet wallet;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "system_account_id")
  private SystemAccount systemAccount;

  @Column(name = "payment_id")
  private Integer paymentId;

  @Column(name = "operation_id", nullable = false)
  private UUID operationId;

  @Column(name = "audit_record_id")
  private Integer auditRecordId;

  @Enumerated(EnumType.STRING)
  @Column(name = "entry_type", nullable = false, length = 40, columnDefinition = "varchar(40)")
  private LedgerEntryType entryType;

  @Enumerated(EnumType.STRING)
  @Column(name = "direction", nullable = false, length = 10, columnDefinition = "varchar(10)")
  private LedgerDirection direction;

  @Column(name = "amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal amount;

  @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
  private String currencyCode;

  @Column(name = "payment_reference", length = 64, columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(name = "reference_type", length = 40, columnDefinition = "varchar(40)")
  private String referenceType;

  @Column(name = "reference_id", length = 64, columnDefinition = "varchar(64)")
  private String referenceId;

  @Column(name = "note", length = 255, columnDefinition = "nvarchar(255)")
  private String note;

  @Column(
      name = "created_at",
      nullable = false,
      updatable = false,
      columnDefinition = "datetime2(3)")
  private LocalDateTime createdAt;

  protected LedgerEntry() {}

  public static LedgerEntry forWallet(
      Wallet wallet,
      Integer paymentId,
      UUID operationId,
      Integer auditRecordId,
      LedgerEntryType entryType,
      LedgerDirection direction,
      BigDecimal amount,
      String paymentReference,
      String referenceType,
      String referenceId,
      String note,
      LocalDateTime now) {
    return build(
        wallet,
        null,
        paymentId,
        operationId,
        auditRecordId,
        entryType,
        direction,
        amount,
        paymentReference,
        referenceType,
        referenceId,
        note,
        now);
  }

  public static LedgerEntry forSystemAccount(
      SystemAccount systemAccount,
      Integer paymentId,
      UUID operationId,
      Integer auditRecordId,
      LedgerEntryType entryType,
      LedgerDirection direction,
      BigDecimal amount,
      String paymentReference,
      String referenceType,
      String referenceId,
      String note,
      LocalDateTime now) {
    return build(
        null,
        systemAccount,
        paymentId,
        operationId,
        auditRecordId,
        entryType,
        direction,
        amount,
        paymentReference,
        referenceType,
        referenceId,
        note,
        now);
  }

  private static LedgerEntry build(
      Wallet wallet,
      SystemAccount systemAccount,
      Integer paymentId,
      UUID operationId,
      Integer auditRecordId,
      LedgerEntryType entryType,
      LedgerDirection direction,
      BigDecimal amount,
      String paymentReference,
      String referenceType,
      String referenceId,
      String note,
      LocalDateTime now) {
    if ((wallet == null) == (systemAccount == null)) {
      throw new IllegalArgumentException(
          "LedgerEntry must target exactly one owner: wallet OR systemAccount");
    }
    LedgerEntry entry = new LedgerEntry();
    entry.wallet = wallet;
    entry.systemAccount = systemAccount;
    entry.paymentId = paymentId;
    entry.operationId = operationId;
    entry.auditRecordId = auditRecordId;
    entry.entryType = entryType;
    entry.direction = direction;
    entry.amount = amount;
    entry.currencyCode = "EGP";
    entry.paymentReference = paymentReference;
    entry.referenceType = referenceType;
    entry.referenceId = referenceId;
    entry.note = note;
    entry.createdAt = now;
    return entry;
  }

  @PrePersist
  void onPersist() {
    // Insertion is allowed; created_at is DB-defaulted but we keep the entity side explicit.
  }

  @PreUpdate
  void onUpdate() {
    throw new IllegalStateException(
        "Ledger entries are immutable and cannot be updated (AC-05.3).");
  }

  @PreRemove
  void onRemove() {
    throw new IllegalStateException(
        "Ledger entries are immutable and cannot be deleted (AC-05.3).");
  }

  public Integer getId() {
    return id;
  }

  public Wallet getWallet() {
    return wallet;
  }

  public SystemAccount getSystemAccount() {
    return systemAccount;
  }

  public Integer getPaymentId() {
    return paymentId;
  }

  public UUID getOperationId() {
    return operationId;
  }

  public Integer getAuditRecordId() {
    return auditRecordId;
  }

  public LedgerEntryType getEntryType() {
    return entryType;
  }

  public LedgerDirection getDirection() {
    return direction;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrencyCode() {
    return currencyCode;
  }

  public String getPaymentReference() {
    return paymentReference;
  }

  public String getReferenceType() {
    return referenceType;
  }

  public String getReferenceId() {
    return referenceId;
  }

  public String getNote() {
    return note;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
