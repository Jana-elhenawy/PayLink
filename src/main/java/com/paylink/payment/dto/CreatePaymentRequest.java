package com.paylink.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Request payload to initiate and process a bill payment. */
@Schema(description = "Request payload to initiate and process a bill payment")
public record CreatePaymentRequest(
    @Schema(
            description = "Optional in body when provided via the Idempotency-Key HTTP header",
            example = "pay-2026-0001",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String idempotencyKey,
    @Schema(
            description = "Customer user account ID",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Integer userId,
    @Schema(
            description = "Customer wallet ID",
            example = "10",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Integer walletId,
    @Schema(
            description = "Target biller code",
            example = "ELECTROCO",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String billerCode,
    @Schema(
            description = "Target service code",
            example = "ELECTRICITY",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String serviceCode,
    @Schema(
            description = "Customer account/meter/phone identifier at the biller",
            example = "MTR-123456",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String accountIdentifier,
    @Schema(
            description =
                "Bill amount in EGP (DECIMAL(18,2), >= 0.01; business rules enforce 5.00..10000.00)",
            example = "100.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 16, fraction = 2)
        BigDecimal amount,
    @Schema(
            description =
                "Agent user account ID (required when caller role is AGENT; forbidden for CUSTOMER)",
            example = "77",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive
        Integer agentId,
    @Schema(
            description = "Optional agent wallet ID for commission credit (forbidden for CUSTOMER)",
            example = "770",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive
        Integer agentWalletId) {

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
