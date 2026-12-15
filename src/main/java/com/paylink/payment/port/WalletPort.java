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

  /**
   * Optional agent-wallet credit hook.
   *
   * <p>Default no-op keeps Part 1 wallet implementations and tests source-compatible until Jana's
   * module exposes agent wallets.
   */
  default void creditAgentCommission(Integer agentWalletId, Integer paymentId, BigDecimal amount) {
    // Optional capability; wallet modules without agent wallets can safely ignore it.
  }

  record HoldFundsResult(
      boolean success, String holdReference, String failureReasonCode, String failureMessage) {}
}
