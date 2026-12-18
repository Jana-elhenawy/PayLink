package com.paylink.wallet.adapter;

import com.paylink.domain.wallet.Wallet;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidAmountException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.exception.WalletNotFoundException;
import com.paylink.wallet.port.WalletOperationsPort;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Bridges Mazen's Payment Processing {@link WalletPort} boundary to Jana's atomic, idempotent
 * {@link WalletOperationsPort}.
 *
 * <p>Generates deterministic {@link UUID} operation IDs per {@code (action, paymentId)} so retries
 * of hold, capture, and release are idempotent at the wallet and ledger layers.
 */
@Component
public class WalletPortAdapter implements WalletPort {

  private static final BigDecimal AGENT_COMMISSION_RATE = new BigDecimal("0.40");

  private final WalletOperationsPort walletOperationsPort;
  private final WalletRepository walletRepository;
  private final PaymentRepository paymentRepository;

  public WalletPortAdapter(
      WalletOperationsPort walletOperationsPort,
      WalletRepository walletRepository,
      PaymentRepository paymentRepository) {
    this.walletOperationsPort = walletOperationsPort;
    this.walletRepository = walletRepository;
    this.paymentRepository = paymentRepository;
  }

  @Override
  public HoldFundsResult holdFunds(Integer walletId, Integer paymentId, BigDecimal amount) {
    if (walletId == null || paymentId == null || amount == null) {
      return new HoldFundsResult(
          false, null, "INVALID_HOLD_REQUEST", "walletId, paymentId, and amount are required.");
    }

    Optional<Wallet> walletOpt = walletRepository.findById(walletId);
    if (walletOpt.isEmpty()) {
      return new HoldFundsResult(false, null, "WALLET_NOT_FOUND", "Wallet not found: " + walletId);
    }

    Wallet wallet = walletOpt.get();
    Optional<Payment> paymentOpt = paymentRepository.findById(paymentId);
    String paymentReference = paymentOpt.map(Payment::getReference).orElse("PAY-" + paymentId);
    Integer customerUserId =
        paymentOpt.map(Payment::getUserId).orElseGet(() -> wallet.getUserAccount().getId());

    UUID holdOperationId = operationId("HOLD", paymentId);
    try {
      walletOperationsPort.reserveHold(
          holdOperationId,
          customerUserId,
          paymentId,
          paymentReference,
          amount,
          "Hold for payment " + paymentReference);
      return new HoldFundsResult(true, holdOperationId.toString(), null, null);
    } catch (InsufficientFundsException ex) {
      return new HoldFundsResult(false, null, ex.getCode(), ex.getMessage());
    } catch (InvalidHoldStateException | WalletNotFoundException | InvalidAmountException ex) {
      return new HoldFundsResult(false, null, ex.getCode(), ex.getMessage());
    }
  }

  @Override
  public void captureHold(Integer paymentId) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(paymentId)));

    BigDecimal feeAmount =
        payment.getFeeAmount() != null
            ? payment.getFeeAmount()
            : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    BigDecimal commissionAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    if (payment.getAgentId() != null && feeAmount.compareTo(BigDecimal.ZERO) > 0) {
      commissionAmount =
          feeAmount.multiply(AGENT_COMMISSION_RATE).setScale(2, RoundingMode.HALF_UP);
    }

    walletOperationsPort.captureHold(
        operationId("CAPTURE", paymentId),
        payment.getReference(),
        payment.getBillAmount(),
        feeAmount,
        payment.getAgentId(),
        commissionAmount,
        "Capture for payment " + payment.getReference());
  }

  @Override
  public void releaseHold(Integer paymentId) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException(String.valueOf(paymentId)));

    walletOperationsPort.releaseHold(
        operationId("RELEASE", paymentId),
        payment.getReference(),
        "Release hold for payment " + payment.getReference());
  }

  @Override
  public void creditAgentCommission(Integer agentWalletId, Integer paymentId, BigDecimal amount) {
    // Agent commission (40% of fee) is posted atomically inside captureHold() under the same
    // operation_id so FEE_INCOME debit and agent wallet credit remain zero-sum and cannot
    // double-credit on completion retries.
  }

  static UUID operationId(String action, Integer paymentId) {
    return UUID.nameUUIDFromBytes((action + ":" + paymentId).getBytes(StandardCharsets.UTF_8));
  }
}
