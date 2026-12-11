package com.paylink.payment.port;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Integration boundary for Jana's Wallet module.
 *
 * <p>Payment Processing coordinates holds, captures, and releases strictly through this contract.
 */
public interface WalletPort {

  HoldFundsResult holdFunds(HoldFundsCommand command);

  void captureHold(CaptureHoldCommand command);

  void releaseHold(ReleaseHoldCommand command);

  record HoldFundsCommand(UUID walletId, String paymentReference, BigDecimal amount) {}

  record HoldFundsResult(
      boolean success, String holdReference, String failureReasonCode, String failureMessage) {}

  record CaptureHoldCommand(
      UUID walletId, String paymentReference, String holdReference, BigDecimal amount) {}

  record ReleaseHoldCommand(
      UUID walletId,
      String paymentReference,
      String holdReference,
      BigDecimal amount,
      String reason) {}
}
