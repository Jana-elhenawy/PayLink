package com.paylink.support.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Summary row returned by support payment search (US-20). */
public record SupportPaymentSummaryDto(
    Integer paymentId,
    String paymentReference,
    Integer customerId,
    String billerCode,
    BigDecimal amount,
    BigDecimal fee,
    BigDecimal total,
    String state,
    Integer agentId,
    String terminalId,
    Instant createdAt,
    Instant updatedAt) {}
