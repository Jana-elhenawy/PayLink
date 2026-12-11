package com.paylink.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

/** Request payload to inquire a biller for amount, fee, and total before payment. */
public record BillInquiryRequest(
    @NotBlank String billerCode,
    @NotBlank String serviceCode,
    @NotBlank String accountIdentifier,
    @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {}
