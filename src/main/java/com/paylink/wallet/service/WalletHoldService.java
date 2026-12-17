package com.paylink.wallet.service;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.service.AuditService;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletHold;
import com.paylink.domain.wallet.WalletHoldStatus;
import com.paylink.domain.wallet.WalletStatus;
import com.paylink.ledger.service.LedgerService;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidAmountException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.exception.WalletNotFoundException;
import com.paylink.wallet.port.WalletOperationsPort;
import com.paylink.wallet.repository.WalletHoldRepository;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Atomic wallet hold reservation, release, and capture service (US-05, HC-3, HC-4, AC-25.8).
 *
 * <p>Uses pessimistic write locks ({@code UPDLOCK, ROWLOCK} in SQL Server) on {@link Wallet} and
 * {@link WalletHold} to prevent concurrent double-spends (HC-4) and state-transition races.
 */
@Service
public class WalletHoldService implements WalletOperationsPort {

  private static final String AUDIT_COMPONENT = "WalletHoldService";

  private final WalletRepository walletRepository;
  private final WalletHoldRepository walletHoldRepository;
  private final LedgerService ledgerService;
  private final AuditService auditService;

  public WalletHoldService(
      WalletRepository walletRepository,
      WalletHoldRepository walletHoldRepository,
      LedgerService ledgerService,
      AuditService auditService) {
    this.walletRepository = walletRepository;
    this.walletHoldRepository = walletHoldRepository;
    this.ledgerService = ledgerService;
    this.auditService = auditService;
  }

  @Override
  @Transactional(readOnly = true)
  public WalletBalanceResponse getBalancesByUserId(Integer userId) {
    Wallet wallet =
        walletRepository
            .findByUserAccountId(userId)
            .orElseThrow(() -> new WalletNotFoundException("Wallet not found for user " + userId));
    return ledgerService.getBalances(wallet);
  }

  @Override
  @Transactional
  public UUID reserveHold(
      Integer customerUserId,
      Integer paymentId,
      String paymentReference,
      BigDecimal totalAmount,
      String note) {
    BigDecimal normalizedAmount = LedgerService.normalizePositiveAmount(totalAmount, "totalAmount");
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference is required");
    }

    Wallet wallet =
        walletRepository
            .findByUserAccountIdForUpdate(customerUserId)
            .orElseThrow(
                () -> new WalletNotFoundException("Wallet not found for user " + customerUserId));
    if (wallet.getStatus() != WalletStatus.ACTIVE) {
      throw new InvalidHoldStateException("Wallet is not ACTIVE: " + wallet.getStatus());
    }

    WalletBalanceResponse balances = ledgerService.getBalances(wallet);
    if (balances.availableBalance().compareTo(normalizedAmount) < 0) {
      throw InsufficientFundsException.wallet();
    }

    UUID operationId = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

    AuditLogResponse audit =
        auditService.record(
            RecordAuditCommand.forSystem(
                AUDIT_COMPONENT,
                "WALLET_HOLD_RESERVE",
                "WALLET",
                wallet.getId().toString(),
                "Reserve " + normalizedAmount + " EGP for payment " + paymentReference,
                operationId,
                "available=" + balances.availableBalance() + ",held=" + balances.heldBalance(),
                "available="
                    + balances.availableBalance().subtract(normalizedAmount)
                    + ",held="
                    + balances.heldBalance().add(normalizedAmount)));

    WalletHold hold =
        WalletHold.reserve(
            wallet, paymentId, paymentReference, operationId, normalizedAmount, note, now);
    walletHoldRepository.save(hold);

    ledgerService.postHold(
        wallet,
        paymentId,
        paymentReference,
        normalizedAmount,
        operationId,
        audit.id(),
        note != null ? note : "Hold for payment " + paymentReference);

    return operationId;
  }

  @Override
  @Transactional
  public UUID releaseHold(String paymentReference, String reason) {
    WalletHold hold =
        walletHoldRepository
            .findByPaymentReferenceForUpdate(paymentReference)
            .orElseThrow(
                () ->
                    new InvalidHoldStateException(
                        "No hold found for paymentReference=" + paymentReference));
    if (hold.getStatus() != WalletHoldStatus.HELD) {
      throw new InvalidHoldStateException(
          "Hold for paymentReference=" + paymentReference + " is already " + hold.getStatus());
    }

    Wallet wallet =
        walletRepository
            .findByIdForUpdate(hold.getWallet().getId())
            .orElseThrow(
                () -> new WalletNotFoundException("Wallet not found: " + hold.getWallet().getId()));

    UUID operationId = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    String auditReason =
        (reason != null && !reason.isBlank()) ? reason : "Hold released for " + paymentReference;

    AuditLogResponse audit =
        auditService.record(
            RecordAuditCommand.forSystem(
                AUDIT_COMPONENT,
                "WALLET_HOLD_RELEASE",
                "WALLET_HOLD",
                hold.getId().toString(),
                auditReason,
                operationId,
                "status=HELD,amount=" + hold.getAmount(),
                "status=RELEASED,amount=" + hold.getAmount()));

    hold.release(operationId, auditReason, now);
    walletHoldRepository.save(hold);

    ledgerService.postHoldRelease(
        wallet,
        hold.getPaymentId(),
        hold.getPaymentReference(),
        hold.getAmount(),
        operationId,
        audit.id(),
        auditReason);

    return operationId;
  }

  @Override
  @Transactional
  public UUID captureHold(
      String paymentReference,
      BigDecimal billAmount,
      BigDecimal feeAmount,
      Integer agentUserId,
      BigDecimal commissionAmount,
      String reason) {
    BigDecimal normalizedBill = LedgerService.normalizePositiveAmount(billAmount, "billAmount");
    BigDecimal normalizedFee = LedgerService.normalizeNonNegativeAmount(feeAmount, "feeAmount");
    BigDecimal normalizedCommission =
        commissionAmount != null
            ? LedgerService.normalizeNonNegativeAmount(commissionAmount, "commissionAmount")
            : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

    WalletHold hold =
        walletHoldRepository
            .findByPaymentReferenceForUpdate(paymentReference)
            .orElseThrow(
                () ->
                    new InvalidHoldStateException(
                        "No hold found for paymentReference=" + paymentReference));
    if (hold.getStatus() != WalletHoldStatus.HELD) {
      throw new InvalidHoldStateException(
          "Hold for paymentReference=" + paymentReference + " is already " + hold.getStatus());
    }

    BigDecimal expectedTotal = normalizedBill.add(normalizedFee);
    if (hold.getAmount().compareTo(expectedTotal) != 0) {
      throw new InvalidAmountException(
          "Captured bill+fee ("
              + expectedTotal
              + ") does not match held amount ("
              + hold.getAmount()
              + ")");
    }
    if (normalizedCommission.compareTo(normalizedFee) > 0) {
      throw new InvalidAmountException("Agent commission cannot exceed fee amount");
    }

    Wallet agentWallet = null;
    if (agentUserId != null && normalizedCommission.compareTo(BigDecimal.ZERO) > 0) {
      agentWallet =
          walletRepository
              .findByUserAccountIdForUpdate(agentUserId)
              .orElseThrow(
                  () ->
                      new WalletNotFoundException(
                          "Agent wallet not found for user " + agentUserId));
    }

    UUID operationId = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    String auditReason =
        (reason != null && !reason.isBlank()) ? reason : "Hold captured for " + paymentReference;

    AuditLogResponse audit =
        auditService.record(
            RecordAuditCommand.forSystem(
                AUDIT_COMPONENT,
                "WALLET_HOLD_CAPTURE",
                "WALLET_HOLD",
                hold.getId().toString(),
                auditReason,
                operationId,
                "status=HELD,amount=" + hold.getAmount(),
                "status=CAPTURED,bill="
                    + normalizedBill
                    + ",fee="
                    + normalizedFee
                    + ",commission="
                    + normalizedCommission));

    hold.capture(operationId, auditReason, now);
    walletHoldRepository.save(hold);

    ledgerService.postHoldCapture(
        hold.getPaymentId(),
        hold.getPaymentReference(),
        hold.getAmount(),
        normalizedBill,
        normalizedFee,
        agentWallet,
        normalizedCommission,
        operationId,
        audit.id(),
        auditReason);

    return operationId;
  }
}
