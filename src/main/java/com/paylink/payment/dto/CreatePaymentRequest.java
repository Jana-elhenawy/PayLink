package com.paylink.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/** Request payload to initiate and process a bill payment. */
public record CreatePaymentRequest(
    String idempotencyKey,
    @NotNull UUID userId,
    @NotNull UUID walletId,
    @NotBlank String billerCode,
    @NotBlank String serviceCode,
    @NotBlank String accountIdentifier,
    @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {

  public CreatePaymentRequest withIdempotencyKey(String key) {
    return new CreatePaymentRequest(
        key, userId, walletId, billerCode, serviceCode, accountIdentifier, amount);
  }
}
