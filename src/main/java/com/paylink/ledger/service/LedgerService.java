package com.paylink.ledger.service;

import com.paylink.domain.ledger.LedgerDirection;
import com.paylink.domain.ledger.LedgerEntry;
import com.paylink.domain.ledger.LedgerEntryType;
import com.paylink.domain.ledger.SystemAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.ledger.repository.LedgerEntryRepository;
import com.paylink.ledger.repository.SystemAccountRepository;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.InvalidAmountException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authoritative ledger service (US-05). Derives available and held balances exclusively from
 * immutable {@link LedgerEntry} rows and posts zero-sum double-entry sets for every financial
 * operation.
 */
@Service
public class LedgerService {

  public static final String CODE_PAYLINK_CLEARING = "PAYLINK_CLEARING";
  public static final String CODE_PAYLINK_HOLD_CLEARING = "PAYLINK_HOLD_CLEARING";
  public static final String CODE_FEE_INCOME = "FEE_INCOME";
  public static final String CODE_BILLER_CLEARING = "BILLER_CLEARING";

  private final LedgerEntryRepository ledgerEntryRepository;
  private final SystemAccountRepository systemAccountRepository;

  public LedgerService(
      LedgerEntryRepository ledgerEntryRepository,
      SystemAccountRepository systemAccountRepository) {
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.systemAccountRepository = systemAccountRepository;
  }

  /** Validates that an amount is positive and has at most 2 decimal places (BR-14, AC-04.5). */
  public static BigDecimal normalizePositiveAmount(BigDecimal amount, String fieldName) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || amount.scale() > 2) {
      throw new InvalidAmountException(
          fieldName + " must be greater than 0.00 with at most 2 decimal places");
    }
    return amount.setScale(2, RoundingMode.UNNECESSARY);
  }

  /** Validates non-negative monetary amounts (e.g. zero fee under promotion). */
  public static BigDecimal normalizeNonNegativeAmount(BigDecimal amount, String fieldName) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0 || amount.scale() > 2) {
      throw new InvalidAmountException(
          fieldName + " must be 0.00 or greater with at most 2 decimal places");
    }
    return amount.setScale(2, RoundingMode.UNNECESSARY);
  }

  @Transactional(readOnly = true)
  public List<LedgerEntry> findEntriesByOperationId(UUID operationId) {
    return ledgerEntryRepository.findByOperationId(operationId);
  }

  @Transactional(readOnly = true)
  public WalletBalanceResponse getBalances(Wallet wallet) {
    BigDecimal available =
        ledgerEntryRepository
            .computeAvailableBalance(wallet.getId())
            .setScale(2, RoundingMode.HALF_UP);
    BigDecimal unreleasedHolds = ledgerEntryRepository.computeUnreleasedHoldBalance(wallet.getId());
    BigDecimal capturedHolds =
        ledgerEntryRepository.computeCapturedHoldAmountForWallet(
            wallet.getId(), CODE_PAYLINK_HOLD_CLEARING);
    BigDecimal held =
        unreleasedHolds
            .subtract(capturedHolds)
            .max(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP);
    return new WalletBalanceResponse(wallet.getId(), wallet.getCurrencyCode(), available, held);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void postCardTopUp(
      Wallet targetWallet,
      BigDecimal amount,
      UUID operationId,
      Integer auditRecordId,
      Integer topUpId,
      String note) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    SystemAccount clearing = requireSystemAccount(CODE_PAYLINK_CLEARING);
    String refId = topUpId != null ? topUpId.toString() : operationId.toString();

    ledgerEntryRepository.saveAll(
        List.of(
            LedgerEntry.forWallet(
                targetWallet,
                null,
                operationId,
                auditRecordId,
                LedgerEntryType.TOP_UP,
                LedgerDirection.CREDIT,
                amount,
                null,
                "TOP_UP",
                refId,
                note,
                now),
            LedgerEntry.forSystemAccount(
                clearing,
                null,
                operationId,
                auditRecordId,
                LedgerEntryType.TOP_UP,
                LedgerDirection.DEBIT,
                amount,
                null,
                "TOP_UP",
                refId,
                note,
                now)));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void postAgentCashTopUp(
      Wallet customerWallet,
      Wallet agentWallet,
      BigDecimal amount,
      UUID operationId,
      Integer auditRecordId,
      Integer topUpId,
      String note) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    String refId = topUpId != null ? topUpId.toString() : operationId.toString();

    ledgerEntryRepository.saveAll(
        List.of(
            LedgerEntry.forWallet(
                customerWallet,
                null,
                operationId,
                auditRecordId,
                LedgerEntryType.TOP_UP,
                LedgerDirection.CREDIT,
                amount,
                null,
                "AGENT_CASH_TOP_UP",
                refId,
                note,
                now),
            LedgerEntry.forWallet(
                agentWallet,
                null,
                operationId,
                auditRecordId,
                LedgerEntryType.TOP_UP,
                LedgerDirection.DEBIT,
                amount,
                null,
                "AGENT_CASH_TOP_UP",
                refId,
                note,
                now)));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void postHold(
      Wallet customerWallet,
      Integer paymentId,
      String paymentReference,
      BigDecimal totalAmount,
      UUID operationId,
      Integer auditRecordId,
      String note) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    SystemAccount holdClearing = requireSystemAccount(CODE_PAYLINK_HOLD_CLEARING);

    ledgerEntryRepository.saveAll(
        List.of(
            LedgerEntry.forWallet(
                customerWallet,
                paymentId,
                operationId,
                auditRecordId,
                LedgerEntryType.HOLD,
                LedgerDirection.DEBIT,
                totalAmount,
                paymentReference,
                "WALLET_HOLD",
                paymentReference,
                note,
                now),
            LedgerEntry.forSystemAccount(
                holdClearing,
                paymentId,
                operationId,
                auditRecordId,
                LedgerEntryType.HOLD,
                LedgerDirection.CREDIT,
                totalAmount,
                paymentReference,
                "WALLET_HOLD",
                paymentReference,
                note,
                now)));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void postHoldRelease(
      Wallet customerWallet,
      Integer paymentId,
      String paymentReference,
      BigDecimal totalAmount,
      UUID operationId,
      Integer auditRecordId,
      String note) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    SystemAccount holdClearing = requireSystemAccount(CODE_PAYLINK_HOLD_CLEARING);

    ledgerEntryRepository.saveAll(
        List.of(
            LedgerEntry.forWallet(
                customerWallet,
                paymentId,
                operationId,
                auditRecordId,
                LedgerEntryType.HOLD_RELEASE,
                LedgerDirection.CREDIT,
                totalAmount,
                paymentReference,
                "WALLET_HOLD",
                paymentReference,
                note,
                now),
            LedgerEntry.forSystemAccount(
                holdClearing,
                paymentId,
                operationId,
                auditRecordId,
                LedgerEntryType.HOLD_RELEASE,
                LedgerDirection.DEBIT,
                totalAmount,
                paymentReference,
                "WALLET_HOLD",
                paymentReference,
                note,
                now)));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void postHoldCapture(
      Integer paymentId,
      String paymentReference,
      BigDecimal totalAmount,
      BigDecimal billAmount,
      BigDecimal feeAmount,
      Wallet agentWallet,
      BigDecimal commissionAmount,
      UUID operationId,
      Integer auditRecordId,
      String note) {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    SystemAccount holdClearing = requireSystemAccount(CODE_PAYLINK_HOLD_CLEARING);
    SystemAccount billerClearing = requireSystemAccount(CODE_BILLER_CLEARING);
    SystemAccount feeIncome = requireSystemAccount(CODE_FEE_INCOME);

    List<LedgerEntry> entries = new ArrayList<>();
    entries.add(
        LedgerEntry.forSystemAccount(
            holdClearing,
            paymentId,
            operationId,
            auditRecordId,
            LedgerEntryType.PAYMENT_CAPTURE,
            LedgerDirection.DEBIT,
            totalAmount,
            paymentReference,
            "PAYMENT",
            paymentReference,
            note,
            now));
    entries.add(
        LedgerEntry.forSystemAccount(
            billerClearing,
            paymentId,
            operationId,
            auditRecordId,
            LedgerEntryType.PAYMENT_CAPTURE,
            LedgerDirection.CREDIT,
            billAmount,
            paymentReference,
            "PAYMENT",
            paymentReference,
            note,
            now));

    if (feeAmount.compareTo(BigDecimal.ZERO) > 0) {
      entries.add(
          LedgerEntry.forSystemAccount(
              feeIncome,
              paymentId,
              operationId,
              auditRecordId,
              LedgerEntryType.FEE_INCOME,
              LedgerDirection.CREDIT,
              feeAmount,
              paymentReference,
              "PAYMENT",
              paymentReference,
              note,
              now));
    }

    if (agentWallet != null
        && commissionAmount != null
        && commissionAmount.compareTo(BigDecimal.ZERO) > 0) {
      entries.add(
          LedgerEntry.forSystemAccount(
              feeIncome,
              paymentId,
              operationId,
              auditRecordId,
              LedgerEntryType.AGENT_COMMISSION,
              LedgerDirection.DEBIT,
              commissionAmount,
              paymentReference,
              "PAYMENT",
              paymentReference,
              note,
              now));
      entries.add(
          LedgerEntry.forWallet(
              agentWallet,
              paymentId,
              operationId,
              auditRecordId,
              LedgerEntryType.AGENT_COMMISSION,
              LedgerDirection.CREDIT,
              commissionAmount,
              paymentReference,
              "PAYMENT",
              paymentReference,
              note,
              now));
    }

    ledgerEntryRepository.saveAll(entries);
  }

  private SystemAccount requireSystemAccount(String accountCode) {
    return systemAccountRepository
        .findByAccountCode(accountCode)
        .orElseThrow(
            () ->
                new IllegalStateException(
                    "Required system account not configured: " + accountCode));
  }
}
