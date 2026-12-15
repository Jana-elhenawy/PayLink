package com.paylink.domain.wallet;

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

@Entity
@Table(name = "wallet_holds")
public class WalletHold {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "wallet_hold_id", nullable = false)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "wallet_id", nullable = false)
  private Wallet wallet;

  @Column(name = "payment_id")
  private Integer paymentId;

  @Column(name = "payment_reference", length = 64, columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(name = "hold_operation_id", nullable = false)
  private UUID holdOperationId;

  @Column(name = "release_operation_id")
  private UUID releaseOperationId;

  @Column(name = "capture_operation_id")
  private UUID captureOperationId;

  @Column(name = "amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal amount;

  @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
  private String currencyCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private WalletHoldStatus status;

  @Column(name = "held_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime heldAt;

  @Column(name = "released_at", columnDefinition = "datetime2(3)")
  private LocalDateTime releasedAt;

  @Column(name = "captured_at", columnDefinition = "datetime2(3)")
  private LocalDateTime capturedAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime updatedAt;

  @Column(name = "note", length = 255, columnDefinition = "nvarchar(255)")
  private String note;

  protected WalletHold() {}

  public Integer getId() {
    return id;
  }

  public Wallet getWallet() {
    return wallet;
  }

  public Integer getPaymentId() {
    return paymentId;
  }

  public String getPaymentReference() {
    return paymentReference;
  }

  public UUID getHoldOperationId() {
    return holdOperationId;
  }

  public UUID getReleaseOperationId() {
    return releaseOperationId;
  }

  public UUID getCaptureOperationId() {
    return captureOperationId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrencyCode() {
    return currencyCode;
  }

  public WalletHoldStatus getStatus() {
    return status;
  }

  public LocalDateTime getHeldAt() {
    return heldAt;
  }

  public LocalDateTime getReleasedAt() {
    return releasedAt;
  }

  public LocalDateTime getCapturedAt() {
    return capturedAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public String getNote() {
    return note;
  }
}
