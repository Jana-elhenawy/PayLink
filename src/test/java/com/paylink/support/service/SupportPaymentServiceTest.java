package com.paylink.support.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.domain.ledger.LedgerDirection;
import com.paylink.domain.ledger.LedgerEntry;
import com.paylink.domain.ledger.LedgerEntryType;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import com.paylink.notification.service.NotificationService;
import com.paylink.support.dto.SupportBillerResponseDto;
import com.paylink.support.dto.SupportCallbackDto;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.dto.SupportRetryAttemptDto;
import com.paylink.support.dto.SupportStateTransitionDto;
import com.paylink.support.exception.PaymentNotFoundException;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportBillerHistoryPort.BillerHistorySnapshot;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.SupportPaymentLookupPort.SupportPaymentDetails;
import com.paylink.support.port.UnavailableSupportBillerHistoryAdapter;
import com.paylink.support.port.UnavailableSupportPaymentLookupAdapter;
import com.paylink.support.repository.SupportLedgerRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class SupportPaymentServiceTest {

  private SupportPaymentLookupPort paymentLookupPort;
  private SupportBillerHistoryPort billerHistoryPort;
  private SupportLedgerRepository ledgerRepository;
  private NotificationService notificationService;
  private SupportPaymentService service;

  @BeforeEach
  void setUp() {
    paymentLookupPort = mock(SupportPaymentLookupPort.class);
    billerHistoryPort = new UnavailableSupportBillerHistoryAdapter();
    ledgerRepository = mock(SupportLedgerRepository.class);
    notificationService = mock(NotificationService.class);
    service =
        new SupportPaymentService(
            paymentLookupPort, billerHistoryPort, ledgerRepository, notificationService);
  }

  @Test
  void getPaymentHistoryReturnsFullHistoryWithChronologicallyOrderedTransitions() {
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T10:00:02Z");
    Instant t3 = Instant.parse("2026-12-15T10:00:05Z");

    // Deliberately out of chronological order from port to verify service sorting
    List<SupportStateTransitionDto> unsorted =
        List.of(
            new SupportStateTransitionDto("SENT_TO_BILLER", "COMPLETED", "BILLER_CONFIRMED", t3),
            new SupportStateTransitionDto("INITIATED", "FUNDS_HELD", "HOLD_CREATED", t1),
            new SupportStateTransitionDto("FUNDS_HELD", "SENT_TO_BILLER", "DISPATCHED", t2));

    SupportPaymentDetails details =
        new SupportPaymentDetails(
            101,
            "PAY-101",
            42,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            new BigDecimal("352.50"),
            "COMPLETED",
            null,
            7,
            "TERM-01",
            t1,
            t3,
            unsorted);

    when(paymentLookupPort.findByReference("PAY-101")).thenReturn(Optional.of(details));

    LedgerEntry entry = mock(LedgerEntry.class);
    when(entry.getId()).thenReturn(500);
    when(entry.getEntryType()).thenReturn(LedgerEntryType.PAYMENT_CAPTURE);
    when(entry.getDirection()).thenReturn(LedgerDirection.DEBIT);
    when(entry.getAmount()).thenReturn(new BigDecimal("352.50"));
    when(entry.getCurrencyCode()).thenReturn("EGP");
    when(entry.getOperationId()).thenReturn(UUID.randomUUID());
    when(entry.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 12, 15, 10, 0, 5));
    when(ledgerRepository.findByPaymentReferenceOrderByCreatedAtAscIdAsc("PAY-101"))
        .thenReturn(List.of(entry));

    NotificationResponse notif =
        new NotificationResponse(
            1,
            "PAY-101",
            42,
            NotificationChannel.SMS,
            "PAYMENT_COMPLETED",
            NotificationStatus.DELIVERED,
            1,
            null,
            null,
            t3,
            List.of());
    when(notificationService.getByPaymentReference("PAY-101")).thenReturn(List.of(notif));

    SupportPaymentHistoryResponse history = service.getPaymentHistory("PAY-101");

    assertEquals("PAY-101", history.paymentReference());
    assertEquals(42, history.customerId());
    assertEquals(7, history.agentId());
    assertEquals("TERM-01", history.terminalId());
    assertEquals(new BigDecimal("352.50"), history.total());

    assertEquals(3, history.stateTransitions().size());
    assertEquals("INITIATED", history.stateTransitions().get(0).fromState());
    assertEquals("FUNDS_HELD", history.stateTransitions().get(1).fromState());
    assertEquals("SENT_TO_BILLER", history.stateTransitions().get(2).fromState());

    assertEquals(1, history.ledgerEntries().size());
    assertEquals("PAYMENT_CAPTURE", history.ledgerEntries().get(0).entryType());
    assertEquals(1, history.notifications().size());
    assertTrue(history.billerResponses().isEmpty());
    assertTrue(history.callbacks().isEmpty());
    assertTrue(history.retryAttempts().isEmpty());
  }

  @Test
  void rejectedPaymentIncludesRejectionReason() {
    Instant t1 = Instant.parse("2026-12-15T11:00:00Z");
    SupportPaymentDetails rejected =
        new SupportPaymentDetails(
            102,
            "PAY-102",
            42,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            new BigDecimal("352.50"),
            "REJECTED",
            "INSUFFICIENT_FUNDS",
            null,
            null,
            t1,
            t1,
            List.of(new SupportStateTransitionDto("INITIATED", "REJECTED", "BALANCE_CHECK", t1)));

    when(paymentLookupPort.findByReference("PAY-102")).thenReturn(Optional.of(rejected));
    when(ledgerRepository.findByPaymentReferenceOrderByCreatedAtAscIdAsc("PAY-102"))
        .thenReturn(List.of());
    when(notificationService.getByPaymentReference("PAY-102")).thenReturn(List.of());

    SupportPaymentHistoryResponse response = service.getPaymentHistory("PAY-102");
    assertEquals("REJECTED", response.state());
    assertEquals("INSUFFICIENT_FUNDS", response.rejectionReason());
  }

  @Test
  void throwsPaymentNotFoundWhenReferenceDoesNotExistOrIsBlank() {
    when(paymentLookupPort.findByReference("MISSING")).thenReturn(Optional.empty());

    PaymentNotFoundException ex =
        assertThrows(PaymentNotFoundException.class, () -> service.getPaymentHistory("MISSING"));
    assertEquals("PAYMENT_NOT_FOUND", ex.getCode());
    assertThrows(PaymentNotFoundException.class, () -> service.getPaymentHistory("   "));
  }

  @Test
  void includesBillerResponsesCallbacksAndRetryAttemptsWhenPresent() {
    Instant t1 = Instant.parse("2026-12-15T12:00:00Z");
    SupportBillerHistoryPort populatedBillerPort =
        ref ->
            new BillerHistorySnapshot(
                List.of(new SupportBillerResponseDto("TOPUPNET", "202", "ACCEPTED", "Pending", t1)),
                List.of(new SupportCallbackDto("EVT-1", "SUCCESS", true, t1.plusSeconds(5))),
                List.of(
                    new SupportRetryAttemptDto(
                        1, "TIMEOUT", "Read timed out", t1.plusSeconds(10))));
    SupportPaymentService svcWithBiller =
        new SupportPaymentService(
            paymentLookupPort, populatedBillerPort, ledgerRepository, notificationService);

    SupportPaymentDetails details =
        new SupportPaymentDetails(
            105,
            "PAY-105",
            42,
            "TOPUPNET",
            "MOBILE_TOPUP",
            "01000000000",
            new BigDecimal("100.00"),
            new BigDecimal("1.50"),
            new BigDecimal("101.50"),
            "COMPLETED",
            null,
            null,
            null,
            t1,
            t1.plusSeconds(5),
            List.of());
    when(paymentLookupPort.findByReference("PAY-105")).thenReturn(Optional.of(details));
    when(ledgerRepository.findByPaymentReferenceOrderByCreatedAtAscIdAsc("PAY-105"))
        .thenReturn(List.of());
    when(notificationService.getByPaymentReference("PAY-105")).thenReturn(List.of());

    SupportPaymentHistoryResponse response = svcWithBiller.getPaymentHistory("PAY-105");
    assertEquals(1, response.billerResponses().size());
    assertEquals(1, response.callbacks().size());
    assertTrue(response.callbacks().get(0).duplicateIgnored());
    assertEquals(1, response.retryAttempts().size());
  }

  @Test
  void searchPaymentsNormalizesBlankStatusAndDelegates() {
    Pageable pageable = PageRequest.of(0, 20);
    Instant from = Instant.parse("2026-12-15T00:00:00Z");
    Instant to = Instant.parse("2026-12-16T00:00:00Z");
    when(paymentLookupPort.search(null, 42, from, to, pageable))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    Page<SupportPaymentSummaryDto> page = service.searchPayments("  ", 42, from, to, pageable);

    assertEquals(0, page.getTotalElements());
    verify(paymentLookupPort).search(null, 42, from, to, pageable);
  }

  @Test
  void unavailableAdaptersReturnEmptyResults() {
    UnavailableSupportPaymentLookupAdapter unavailableLookup =
        new UnavailableSupportPaymentLookupAdapter();
    assertTrue(unavailableLookup.findByReference("PAY-1").isEmpty());
    assertTrue(unavailableLookup.search(null, null, null, null, PageRequest.of(0, 10)).isEmpty());
  }
}
