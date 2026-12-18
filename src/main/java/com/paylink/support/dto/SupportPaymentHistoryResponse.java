package com.paylink.support.dto;

import com.paylink.notification.dto.NotificationResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Full read-only payment history returned to support employees (US-20, AC-20.1, AC-20.2). */
@Schema(description = "Full payment history for support investigation")
public record SupportPaymentHistoryResponse(
    @Schema(description = "Internal payment ID", example = "100") Integer paymentId,
    @Schema(description = "Unique payment reference", example = "PAY-1001") String paymentReference,
    @Schema(description = "Customer user ID", example = "5") Integer customerId,
    @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
    @Schema(description = "Service code", example = "ELECTRICITY") String serviceCode,
    @Schema(description = "Customer bill account identifier", example = "ELEC-998877")
        String accountIdentifier,
    @Schema(description = "Bill amount in EGP", example = "100.00") BigDecimal amount,
    @Schema(description = "Service fee in EGP", example = "2.00") BigDecimal fee,
    @Schema(description = "Total amount in EGP", example = "102.00") BigDecimal total,
    @Schema(description = "Current payment state", example = "COMPLETED") String state,
    @Schema(description = "Rejection or failure reason when applicable") String rejectionReason,
    @Schema(description = "Agent user ID when initiated by an agent") Integer agentId,
    @Schema(description = "POS terminal ID when applicable") String terminalId,
    @Schema(description = "UTC creation timestamp", example = "2026-12-15T12:00:00Z")
        Instant createdAt,
    @Schema(description = "UTC last-updated timestamp", example = "2026-12-15T12:00:05Z")
        Instant updatedAt,
    @Schema(description = "Chronological state transitions")
        List<SupportStateTransitionDto> stateTransitions,
    @Schema(description = "Linked immutable ledger entries")
        List<SupportLedgerEntryDto> ledgerEntries,
    @Schema(description = "Biller response records") List<SupportBillerResponseDto> billerResponses,
    @Schema(description = "Received biller callback events") List<SupportCallbackDto> callbacks,
    @Schema(description = "Biller retry/recovery attempts")
        List<SupportRetryAttemptDto> retryAttempts,
    @Schema(description = "Per-channel notification delivery statuses")
        List<NotificationResponse> notifications) {}
