package com.paylink.payment.port;

import java.math.BigDecimal;

/**
 * Integration boundary for Jana's Wallet module.
 *
 * <p>Payment Processing coordinates holds, captures, and releases strictly through this contract.
 */
public interface WalletPort {

  HoldFundsResult holdFunds(Integer walletId, Integer paymentId, BigDecimal amount);

  void captureHold(Integer paymentId);

  void releaseHold(Integer paymentId);

  record HoldFundsResult(
      boolean success, String holdReference, String failureReasonCode, String failureMessage) {}
}
