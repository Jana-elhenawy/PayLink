package com.paylink.support.service;

import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.service.NotificationService;
import com.paylink.support.dto.SupportLedgerEntryDto;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.dto.SupportStateTransitionDto;
import com.paylink.support.exception.PaymentNotFoundException;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportBillerHistoryPort.BillerHistorySnapshot;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.SupportPaymentLookupPort.SupportPaymentDetails;
import com.paylink.support.repository.SupportLedgerRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only service aggregating full payment history and paged search results for support staff
 * (US-20, AC-20.1 to AC-20.5).
 */
@Service
public class SupportPaymentService {

  private final SupportPaymentLookupPort paymentLookupPort;
  private final SupportBillerHistoryPort billerHistoryPort;
  private final SupportLedgerRepository ledgerRepository;
  private final NotificationService notificationService;

  public SupportPaymentService(
      SupportPaymentLookupPort paymentLookupPort,
      SupportBillerHistoryPort billerHistoryPort,
      SupportLedgerRepository ledgerRepository,
      NotificationService notificationService) {
    this.paymentLookupPort = paymentLookupPort;
    this.billerHistoryPort = billerHistoryPort;
    this.ledgerRepository = ledgerRepository;
    this.notificationService = notificationService;
  }

  @Transactional(readOnly = true)
  public SupportPaymentHistoryResponse getPaymentHistory(String reference) {
    String normalizedRef = reference != null ? reference.trim() : "";
    if (normalizedRef.isEmpty()) {
      throw new PaymentNotFoundException(reference);
    }

    SupportPaymentDetails details =
        paymentLookupPort
            .findByReference(normalizedRef)
            .orElseThrow(() -> new PaymentNotFoundException(normalizedRef));

    List<SupportStateTransitionDto> orderedTransitions =
        details.stateTransitions() == null
            ? List.of()
            : details.stateTransitions().stream()
                .sorted(
                    Comparator.comparing(
                        SupportStateTransitionDto::occurredAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

    List<SupportLedgerEntryDto> ledgerEntries =
        ledgerRepository.findByPaymentReferenceOrderByCreatedAtAscIdAsc(normalizedRef).stream()
            .map(SupportLedgerEntryDto::from)
            .toList();

    BillerHistorySnapshot billerHistory = billerHistoryPort.findByPaymentReference(normalizedRef);
    if (billerHistory == null) {
      billerHistory = BillerHistorySnapshot.empty();
    }

    List<NotificationResponse> notifications =
        notificationService.getByPaymentReference(normalizedRef);

    return new SupportPaymentHistoryResponse(
        details.paymentId(),
        details.paymentReference(),
        details.customerId(),
        details.billerCode(),
        details.serviceCode(),
        details.accountIdentifier(),
        details.amount(),
        details.fee(),
        details.total(),
        details.state(),
        details.rejectionReason(),
        details.agentId(),
        details.terminalId(),
        details.createdAt(),
        details.updatedAt(),
        orderedTransitions,
        ledgerEntries,
        billerHistory.billerResponses() != null ? billerHistory.billerResponses() : List.of(),
        billerHistory.callbacks() != null ? billerHistory.callbacks() : List.of(),
        billerHistory.retryAttempts() != null ? billerHistory.retryAttempts() : List.of(),
        notifications != null ? notifications : List.of());
  }

  @Transactional(readOnly = true)
  public Page<SupportPaymentSummaryDto> searchPayments(
      String status, Integer userId, Instant from, Instant to, Pageable pageable) {
    String normalizedStatus = (status == null || status.isBlank()) ? null : status.trim();
    return paymentLookupPort.search(normalizedStatus, userId, from, to, pageable);
  }
}
