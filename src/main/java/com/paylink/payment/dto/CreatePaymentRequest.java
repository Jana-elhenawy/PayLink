package com.paylink.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Request payload to initiate and process a bill payment. */
public record CreatePaymentRequest(
    String idempotencyKey,
    @NotNull Integer userId,
    @NotNull Integer walletId,
    @NotBlank String billerCode,
    @NotBlank String serviceCode,
    @NotBlank String accountIdentifier,
    @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
    @Positive Integer agentId,
    @Positive Integer agentWalletId) {

  /** Backward-compatible constructor for non-agent payments. */
  public CreatePaymentRequest(
      String idempotencyKey,
      Integer userId,
      Integer walletId,
      String billerCode,
      String serviceCode,
      String accountIdentifier,
      BigDecimal amount) {
    this(
        idempotencyKey,
        userId,
        walletId,
        billerCode,
        serviceCode,
        accountIdentifier,
        amount,
        null,
        null);
  }

  public CreatePaymentRequest withIdempotencyKey(String key) {
    return new CreatePaymentRequest(
        key,
        userId,
        walletId,
        billerCode,
        serviceCode,
        accountIdentifier,
        amount,
        agentId,
        agentWalletId);
  }
}
