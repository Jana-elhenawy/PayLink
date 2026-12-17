package com.paylink.topup.dto;

import com.paylink.topup.model.TopUpMethod;
import com.paylink.topup.model.TopUpStatus;
import com.paylink.topup.model.WalletTopUp;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Top-up operation response (US-04). */
@Schema(description = "Top-up operation result")
public record TopUpResponse(
    @Schema(description = "Top-up record ID", example = "100") Integer topUpId,
    @Schema(description = "Credited wallet ID", example = "10") Integer walletId,
    @Schema(description = "Top-up method", example = "CARD") TopUpMethod method,
    @Schema(description = "Credited amount in EGP", example = "500.00") BigDecimal amount,
    @Schema(description = "Currency code", example = "EGP") String currencyCode,
    @Schema(description = "Top-up status", example = "APPROVED") TopUpStatus status,
    @Schema(description = "Financial operation correlation ID") UUID operationId,
    @Schema(description = "Wallet available balance after top-up", example = "500.00")
        BigDecimal availableBalance,
    @Schema(description = "UTC timestamp when top-up was recorded") LocalDateTime createdAt) {

  public static TopUpResponse from(WalletTopUp topUp, BigDecimal availableBalance) {
    return new TopUpResponse(
        topUp.getId(),
        topUp.getWallet().getId(),
        topUp.getMethod(),
        topUp.getAmount(),
        topUp.getCurrencyCode(),
        topUp.getStatus(),
        topUp.getOperationId(),
        availableBalance,
        topUp.getCreatedAt());
  }
}
