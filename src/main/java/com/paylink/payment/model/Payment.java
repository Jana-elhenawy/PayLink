package com.paylink.payment.model;

import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.state.PaymentState;
import com.paylink.payment.state.PaymentStateFactory;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Core payment aggregate enforcing monetary precision and lifecycle state transitions. */
@Entity
@Table(
    name = "payments",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_payments_reference", columnNames = "reference"),
      @UniqueConstraint(name = "uk_payments_idempotency_key", columnNames = "idempotency_key")
    })
public class Payment {

  private static final int MONETARY_SCALE = 2;
  private static final RecoveryBackoffPolicy RECOVERY_BACKOFF_POLICY = new RecoveryBackoffPolicy();

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(
      name = "reference",
      nullable = false,
      length = 64,
      updatable = false,
      columnDefinition = "varchar(64)")
  private String reference;

  @Column(
      name = "idempotency_key",
      nullable = false,
      length = 128,
      updatable = false,
      columnDefinition = "varchar(128)")
  private String idempotencyKey;

  @Column(
      name = "request_hash",
      nullable = false,
      length = 64,
      updatable = false,
      columnDefinition = "varchar(64)")
  private String requestHash;

  @Column(name = "user_id", nullable = false, updatable = false)
  private Integer userId;

  @Column(name = "wallet_id", nullable = false, updatable = false)
  private Integer walletId;

  @Column(name = "agent_id", updatable = false)
  private Integer agentId;

  @Column(name = "agent_wallet_id", updatable = false)
  private Integer agentWalletId;

  @Column(
      name = "biller_code",
      nullable = false,
      length = 50,
      updatable = false,
      columnDefinition = "varchar(50)")
  private String billerCode;

  @Column(
      name = "service_code",
      nullable = false,
      length = 50,
      updatable = false,
      columnDefinition = "varchar(50)")
  private String serviceCode;

  @Column(
      name = "account_identifier",
      nullable = false,
      length = 100,
      updatable = false,
      columnDefinition = "varchar(100)")
  private String accountIdentifier;

  @Column(name = "bill_amount", nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal billAmount;

  @Column(name = "fee_amount", nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal feeAmount;

  @Column(name = "total_amount", nullable = false, precision = 18, scale = 2, updatable = false)
  private BigDecimal totalAmount;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30, columnDefinition = "varchar(30)")
  private PaymentStatus status;

  @Column(name = "hold_reference", length = 64, columnDefinition = "varchar(64)")
  private String holdReference;

  @Column(name = "hold_released", nullable = false)
  private boolean holdReleased;

  @Column(name = "biller_transaction_reference", length = 100, columnDefinition = "varchar(100)")
  private String billerTransactionReference;

  @Column(name = "biller_error_code", length = 64, columnDefinition = "varchar(64)")
  private String billerErrorCode;

  @Column(name = "reason_code", length = 64, columnDefinition = "varchar(64)")
  private String reasonCode;

  @Column(name = "reason_message", length = 255, columnDefinition = "varchar(255)")
  private String reasonMessage;

  @Column(name = "unknown_since", columnDefinition = "datetime2")
  private Instant unknownSince;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "last_retry_at", columnDefinition = "datetime2")
  private Instant lastRetryAt;

  @Column(name = "next_retry_at", columnDefinition = "datetime2")
  private Instant nextRetryAt;

  @Column(name = "reconciliation_required", nullable = false)
  private boolean reconciliationRequired;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2")
  private Instant updatedAt;

  @Version
  @Column(name = "version")
  private Long version;

  @OneToMany(
      mappedBy = "payment",
      cascade = CascadeType.ALL,
      orphanRemoval = true,
      fetch = FetchType.EAGER)
  @OrderBy("transitionedAt ASC")
  private List<PaymentStateTransition> transitions = new ArrayList<>();

  protected Payment() {}

  private Payment(
      String reference,
      String idempotencyKey,
      String requestHash,
      Integer userId,
      Integer walletId,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal billAmount,
      BigDecimal feeAmount,
      Integer agentId,
      Integer agentWalletId) {
    Instant now = Instant.now();
    this.reference = requireNonBlank(reference, "reference");
    this.idempotencyKey = requireNonBlank(idempotencyKey, "idempotencyKey");
    this.requestHash = requireNonBlank(requestHash, "requestHash");
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.walletId = Objects.requireNonNull(walletId, "walletId must not be null");
    this.agentId = agentId;
    this.agentWalletId = agentWalletId;
    this.billerCode = requireNonBlank(billerCode, "billerCode");
    this.serviceCode = requireNonBlank(serviceCode, "serviceCode");
    this.accountIdentifier = requireNonBlank(accountIdentifier, "accountIdentifier");
    this.billAmount = normalizePositiveAmount(billAmount, "billAmount");
    this.feeAmount = normalizeNonNegativeAmount(feeAmount, "feeAmount");
    this.totalAmount =
        this.billAmount.add(this.feeAmount).setScale(MONETARY_SCALE, RoundingMode.UNNECESSARY);
    this.status = PaymentStatus.INITIATED;
    this.holdReleased = false;
    this.retryCount = 0;
    this.reconciliationRequired = false;
    this.createdAt = now;
    this.updatedAt = now;
    this.transitions.add(
        new PaymentStateTransition(
            this, null, PaymentStatus.INITIATED, "PAYMENT_INITIATED", "Payment created", now));
  }

  /** Creates a new payment in the {@link PaymentStatus#INITIATED} state. */
  public static Payment initiate(
      String reference,
      String idempotencyKey,
      String requestHash,
      Integer userId,
      Integer walletId,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal billAmount,
      BigDecimal feeAmount) {
    return initiate(
        reference,
        idempotencyKey,
        requestHash,
        userId,
        walletId,
        billerCode,
        serviceCode,
        accountIdentifier,
        billAmount,
        feeAmount,
        null,
        null);
  }

  /** Creates a new payment with optional agent attribution. */
  public static Payment initiate(
      String reference,
      String idempotencyKey,
      String requestHash,
      Integer userId,
      Integer walletId,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal billAmount,
      BigDecimal feeAmount,
      Integer agentId,
      Integer agentWalletId) {
    return new Payment(
        reference,
        idempotencyKey,
        requestHash,
        userId,
        walletId,
        billerCode,
        serviceCode,
        accountIdentifier,
        billAmount,
        feeAmount,
        agentId,
        agentWalletId);
  }

  public void holdFunds(String holdReference, String trigger) {
    currentState().holdFunds(this, holdReference, trigger);
  }

  public void reject(String reasonCode, String reasonMessage, String trigger) {
    currentState().reject(this, reasonCode, reasonMessage, trigger);
  }

  public void sendToBiller(String trigger) {
    currentState().sendToBiller(this, trigger);
  }

  public void complete(String billerTransactionReference, String trigger) {
    currentState().complete(this, billerTransactionReference, trigger);
  }

  public void fail(
      String reasonCode, String reasonMessage, String billerErrorCode, String trigger) {
    currentState().fail(this, reasonCode, reasonMessage, billerErrorCode, trigger);
  }

  public void markUnknown(String reasonMessage, String trigger) {
    currentState().markUnknown(this, reasonMessage, trigger);
  }

  public void refund(String trigger) {
    currentState().refund(this, trigger);
  }

  /**
   * Marks the wallet hold for this payment as released so callers never issue a duplicate {@code
   * WalletPort.releaseHold} call.
   */
  public void markHoldReleased() {
    this.holdReleased = true;
  }

  /**
   * Records an inconclusive status check on an {@code UNKNOWN} payment.
   *
   * <p>{@code nextRetryAt} may be {@code null} when the retry budget is exhausted; the caller then
   * flags the payment for reconciliation.
   */
  public void recordRetryAttempt(Instant attemptedAt, Instant nextRetryAt) {
    this.retryCount++;
    this.lastRetryAt = Objects.requireNonNull(attemptedAt, "attemptedAt must not be null");
    this.nextRetryAt = nextRetryAt;
    this.updatedAt = attemptedAt;
  }

  /**
   * Stops automatic status checks and leaves the payment in {@code UNKNOWN} for manual
   * reconciliation. The held funds are intentionally not released.
   */
  public void markReconciliationRequired() {
    this.reconciliationRequired = true;
    this.nextRetryAt = null;
    this.updatedAt = Instant.now();
  }

  /**
   * Executes a validated state transition requested by the active {@link PaymentState} instance.
   */
  public void applyStateTransition(
      PaymentState stateHandler,
      PaymentStatus targetStatus,
      String triggerEvent,
      String reason,
      String holdReference,
      String billerTransactionReference,
      String billerErrorCode,
      String reasonCode,
      String reasonMessage) {
    PaymentState activeState = currentState();
    if (stateHandler != activeState || !activeState.allowedTargets().contains(targetStatus)) {
      throw new InvalidPaymentStateTransitionException(this.status, targetStatus);
    }
    Instant now = Instant.now();
    PaymentStatus previousStatus = this.status;
    this.status = targetStatus;
    this.updatedAt = now;

    if (holdReference != null) {
      this.holdReference = holdReference;
    }
    if (billerTransactionReference != null) {
      this.billerTransactionReference = billerTransactionReference;
    }
    if (billerErrorCode != null) {
      this.billerErrorCode = billerErrorCode;
    }
    if (reasonCode != null) {
      this.reasonCode = reasonCode;
    }
    if (reasonMessage != null) {
      this.reasonMessage = reasonMessage;
    }
    if (targetStatus == PaymentStatus.UNKNOWN) {
      if (this.unknownSince == null) {
        this.unknownSince = now;
        this.nextRetryAt = RECOVERY_BACKOFF_POLICY.firstRetryAt(now);
      }
    } else {
      // Resolving an UNKNOWN payment cancels any pending recovery check.
      this.nextRetryAt = null;
    }
    if (targetStatus == PaymentStatus.REFUNDED) {
      this.holdReleased = true;
    }

    this.transitions.add(
        new PaymentStateTransition(this, previousStatus, targetStatus, triggerEvent, reason, now));
  }

  private PaymentState currentState() {
    return PaymentStateFactory.fromStatus(this.status);
  }

  private static String requireNonBlank(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new InvalidPaymentRequestException(fieldName + " must not be blank");
    }
    return value.trim();
  }

  private static BigDecimal normalizePositiveAmount(BigDecimal value, String fieldName) {
    BigDecimal normalized = normalizeScale(value, fieldName);
    if (normalized.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidPaymentRequestException(fieldName + " must be greater than zero");
    }
    return normalized;
  }

  private static BigDecimal normalizeNonNegativeAmount(BigDecimal value, String fieldName) {
    BigDecimal normalized = normalizeScale(value, fieldName);
    if (normalized.compareTo(BigDecimal.ZERO) < 0) {
      throw new InvalidPaymentRequestException(fieldName + " must not be negative");
    }
    return normalized;
  }

  private static BigDecimal normalizeScale(BigDecimal value, String fieldName) {
    if (value == null) {
      throw new InvalidPaymentRequestException(fieldName + " must not be null");
    }
    BigDecimal stripped = value.stripTrailingZeros();
    if (stripped.scale() > MONETARY_SCALE) {
      throw new InvalidPaymentRequestException(fieldName + " must have at most two decimal places");
    }
    return value.setScale(MONETARY_SCALE, RoundingMode.UNNECESSARY);
  }

  public Integer getId() {
    return id;
  }

  public String getReference() {
    return reference;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public String getRequestHash() {
    return requestHash;
  }

  public Integer getUserId() {
    return userId;
  }

  public Integer getWalletId() {
    return walletId;
  }

  public Integer getAgentId() {
    return agentId;
  }

  public Integer getAgentWalletId() {
    return agentWalletId;
  }

  public String getBillerCode() {
    return billerCode;
  }

  public String getServiceCode() {
    return serviceCode;
  }

  public String getAccountIdentifier() {
    return accountIdentifier;
  }

  public BigDecimal getBillAmount() {
    return billAmount;
  }

  public BigDecimal getFeeAmount() {
    return feeAmount;
  }

  public BigDecimal getTotalAmount() {
    return totalAmount;
  }

  public PaymentStatus getStatus() {
    return status;
  }

  public String getHoldReference() {
    return holdReference;
  }

  public boolean isHoldReleased() {
    return holdReleased;
  }

  public String getBillerTransactionReference() {
    return billerTransactionReference;
  }

  public String getBillerErrorCode() {
    return billerErrorCode;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getReasonMessage() {
    return reasonMessage;
  }

  public Instant getUnknownSince() {
    return unknownSince;
  }

  public int getRetryCount() {
    return retryCount;
  }

  public Instant getLastRetryAt() {
    return lastRetryAt;
  }

  public Instant getNextRetryAt() {
    return nextRetryAt;
  }

  public boolean isReconciliationRequired() {
    return reconciliationRequired;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public List<PaymentStateTransition> getTransitions() {
    return Collections.unmodifiableList(transitions);
  }
}
