package com.paylink.wallet.port;

import com.paylink.wallet.dto.WalletBalanceResponse;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Module boundary for Payment Processing (M3) to query ledger-derived balances and execute atomic
 * wallet hold reservations, releases, and captures.
 */
public interface WalletOperationsPort {

  WalletBalanceResponse getBalancesByUserId(Integer userId);

  UUID reserveHold(
      Integer customerUserId,
      Integer paymentId,
      String paymentReference,
      BigDecimal totalAmount,
      String note);

  UUID releaseHold(String paymentReference, String reason);

  UUID captureHold(
      String paymentReference,
      BigDecimal billAmount,
      BigDecimal feeAmount,
      Integer agentUserId,
      BigDecimal commissionAmount,
      String reason);
}
