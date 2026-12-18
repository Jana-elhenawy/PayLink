package com.paylink.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/** Request payload to inquire a biller for amount, fee, and total before payment. */
@Schema(description = "Request payload to inquire a biller for amount, fee, and total")
public record BillInquiryRequest(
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
            description = "Optional requested amount in EGP (DECIMAL(18,2), >= 0.01)",
            example = "100.00",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @DecimalMin("0.01")
        @Digits(integer = 16, fraction = 2)
        BigDecimal amount) {}
