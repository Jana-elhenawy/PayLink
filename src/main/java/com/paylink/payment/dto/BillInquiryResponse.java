package com.paylink.payment.dto;

import java.math.BigDecimal;

/** Response payload showing the inquired bill amount, fee, and total in EGP. */
public record BillInquiryResponse(
    String billerCode,
    String serviceCode,
    String accountIdentifier,
    BigDecimal billAmount,
    BigDecimal fee,
    BigDecimal totalAmount,
    String currency,
    String billerReference) {}
