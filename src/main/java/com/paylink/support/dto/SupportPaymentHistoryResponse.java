package com.paylink.support.dto;

import com.paylink.notification.dto.NotificationResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Full read-only payment history returned to support employees (US-20, AC-20.1, AC-20.2). */
public record SupportPaymentHistoryResponse(
    Integer paymentId,
    String paymentReference,
    Integer customerId,
    String billerCode,
    String serviceCode,
    String accountIdentifier,
    BigDecimal amount,
    BigDecimal fee,
    BigDecimal total,
    String state,
    String rejectionReason,
    Integer agentId,
    String terminalId,
    Instant createdAt,
    Instant updatedAt,
    List<SupportStateTransitionDto> stateTransitions,
    List<SupportLedgerEntryDto> ledgerEntries,
    List<SupportBillerResponseDto> billerResponses,
    List<SupportCallbackDto> callbacks,
    List<SupportRetryAttemptDto> retryAttempts,
    List<NotificationResponse> notifications) {}
