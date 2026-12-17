package com.paylink.reconciliation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.reconciliation.dto.BillerSettlementReport;
import com.paylink.reconciliation.dto.ReconciliationRunResponse;
import com.paylink.reconciliation.dto.SettlementItem;
import com.paylink.reconciliation.entity.ReconciliationRun;
import com.paylink.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import com.paylink.reconciliation.model.ReconciliationStatus;
import com.paylink.reconciliation.repository.ReconciliationRunRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: nightly comparison of biller settlement records against PayLink payments. */
@ExtendWith(MockitoExtension.class)
class ReconciliationServiceTest {

  private static final LocalDate SETTLEMENT_DATE = LocalDate.parse("2026-12-14");
  private static final Instant WINDOW_FROM = Instant.parse("2026-12-14T00:00:00Z");
  private static final Instant WINDOW_TO = Instant.parse("2026-12-15T00:00:00Z");
  private static final Instant NOW = Instant.parse("2026-12-15T01:00:00Z");

  @Mock private PaymentRepository paymentRepository;
  @Mock private ReconciliationRunRepository reconciliationRunRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ReconciliationService reconciliationService;

  @BeforeEach
  void setUp() {
    reconciliationService =
        new ReconciliationService(
            paymentRepository,
            reconciliationRunRepository,
            eventPublisher,
            Clock.fixed(NOW, ZoneOffset.UTC));
    lenient()
        .when(reconciliationRunRepository.saveAndFlush(any(ReconciliationRun.class)))
        .thenAnswer(
            invocation -> {
              ReconciliationRun run = invocation.getArgument(0);
              ReflectionTestUtils.setField(run, "id", 900);
              return run;
            });
  }

  @Test
  @DisplayName("A fully matched settlement report completes the run without discrepancies")
  void shouldCompleteRunWhenBillerAndPayLinkAgree() {
    Payment first = payment(801, "PAY-REC-MATCH-1", PaymentStatus.COMPLETED, "100.00", "2.50");
    Payment second = payment(802, "PAY-REC-MATCH-2", PaymentStatus.COMPLETED, "200.00", "0.00");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(first, second));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem("PAY-REC-MATCH-1", new BigDecimal("100.00"), "PAID", "BT-1"),
                    new SettlementItem(
                        "PAY-REC-MATCH-2", new BigDecimal("200.00"), "CONFIRMED", "BT-2"))));

    assertThat(response.runId()).isEqualTo(900);
    assertThat(response.status()).isEqualTo(ReconciliationStatus.COMPLETED);
    assertThat(response.billerItemCount()).isEqualTo(2);
    assertThat(response.paylinkPaymentCount()).isEqualTo(2);
    assertThat(response.matchedCount()).isEqualTo(2);
    assertThat(response.discrepancyCount()).isZero();
    assertThat(response.criticalDiscrepancyCount()).isZero();
    assertThat(response.discrepancies()).isEmpty();
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName(
      "Biller PAID while PayLink is FAILED is a CRITICAL discrepancy and never mutates state")
  void shouldFlagCriticalDiscrepancyWhenBillerPaidAndPayLinkFailed() {
    Payment failed = payment(803, "PAY-REC-CRIT-1", PaymentStatus.FAILED, "100.00", "2.50");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(failed));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-CRIT-1", new BigDecimal("100.00"), "PAID", "BT-CRIT"))));

    assertThat(response.status()).isEqualTo(ReconciliationStatus.COMPLETED_WITH_DISCREPANCIES);
    assertThat(response.discrepancyCount()).isEqualTo(1);
    assertThat(response.criticalDiscrepancyCount()).isEqualTo(1);
    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type())
                  .isEqualTo(DiscrepancyType.PAID_AT_BILLER_FAILED_IN_PAYLINK);
              assertThat(discrepancy.severity()).isEqualTo(DiscrepancySeverity.CRITICAL);
              assertThat(discrepancy.billerStatus()).isEqualTo("PAID");
              assertThat(discrepancy.paylinkStatus()).isEqualTo("FAILED");
              assertThat(discrepancy.billerAmount()).isEqualByComparingTo("100.00");
              assertThat(discrepancy.paylinkAmount()).isEqualByComparingTo("100.00");
            });

    assertThat(failed.getStatus()).isEqualTo(PaymentStatus.FAILED);
    verify(eventPublisher).publishEvent(any(ReconciliationDiscrepancyDetectedEvent.class));
  }

  @Test
  @DisplayName("Biller PAID while PayLink is UNKNOWN flags a discrepancy and leaves UNKNOWN as-is")
  void shouldFlagDiscrepancyWhenBillerPaidAndPayLinkUnknown() {
    Payment unknown = payment(804, "PAY-REC-UNK-1", PaymentStatus.UNKNOWN, "100.00", "2.50");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(unknown));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-UNK-1", new BigDecimal("100.00"), "CONFIRMED", "BT-UNK"))));

    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type())
                  .isEqualTo(DiscrepancyType.PAID_AT_BILLER_UNKNOWN_IN_PAYLINK);
              assertThat(discrepancy.severity()).isEqualTo(DiscrepancySeverity.HIGH);
              assertThat(discrepancy.paylinkStatus()).isEqualTo("UNKNOWN");
            });
    assertThat(unknown.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    verify(eventPublisher).publishEvent(any(ReconciliationDiscrepancyDetectedEvent.class));
  }

  @Test
  @DisplayName("A settled amount that differs from PayLink money is an AMOUNT_MISMATCH")
  void shouldFlagAmountMismatch() {
    Payment completed = payment(805, "PAY-REC-AMT-1", PaymentStatus.COMPLETED, "100.00", "0.00");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(completed));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-AMT-1", new BigDecimal("120.00"), "PAID", "BT-AMT"))));

    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.AMOUNT_MISMATCH);
              assertThat(discrepancy.severity()).isEqualTo(DiscrepancySeverity.MEDIUM);
              assertThat(discrepancy.billerAmount()).isEqualByComparingTo("120.00");
              assertThat(discrepancy.paylinkAmount()).isEqualByComparingTo("100.00");
            });
  }

  @Test
  @DisplayName("A settled reference missing from PayLink is a MISSING_IN_PAYLINK discrepancy")
  void shouldFlagReferenceMissingInPayLink() {
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of());

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-NOT-IN-PAYLINK", new BigDecimal("50.00"), "PAID", "BT-MISS"))));

    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.MISSING_IN_PAYLINK);
              assertThat(discrepancy.severity()).isEqualTo(DiscrepancySeverity.HIGH);
              assertThat(discrepancy.paymentReference()).isEqualTo("PAY-NOT-IN-PAYLINK");
              assertThat(discrepancy.paylinkStatus()).isNull();
            });
  }

  @Test
  @DisplayName("A COMPLETED PayLink payment absent from the settlement report is MISSING_IN_BILLER")
  void shouldFlagCompletedPaymentMissingInBillerReport() {
    Payment completed = payment(806, "PAY-REC-MISS-1", PaymentStatus.COMPLETED, "100.00", "0.00");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(completed));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport("ELECTROCO", SETTLEMENT_DATE, List.of()));

    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.MISSING_IN_BILLER);
              assertThat(discrepancy.paymentReference()).isEqualTo("PAY-REC-MISS-1");
              assertThat(discrepancy.paylinkStatus()).isEqualTo("COMPLETED");
              assertThat(discrepancy.paylinkAmount()).isEqualByComparingTo("100.00");
            });
  }

  @Test
  @DisplayName(
      "Biller PAID while PayLink is REFUNDED with the same amount is recorded as a discrepancy")
  void shouldFlagRefundedPaymentWhenBillerReportsPaid() {
    Payment refunded = payment(810, "PAY-REC-REF-1", PaymentStatus.REFUNDED, "100.00", "2.50");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(refunded));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-REF-1", new BigDecimal("100.00"), "PAID", "BT-REF"))));

    assertThat(response.matchedCount()).isZero();
    assertThat(response.discrepancyCount()).isGreaterThanOrEqualTo(1);
    assertThat(response.discrepancies())
        .singleElement()
        .satisfies(
            discrepancy -> {
              assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.STATUS_MISMATCH);
              assertThat(discrepancy.paylinkStatus()).isEqualTo("REFUNDED");
              assertThat(discrepancy.billerStatus()).isEqualTo("PAID");
            });
    verify(eventPublisher).publishEvent(any(ReconciliationDiscrepancyDetectedEvent.class));
  }

  @Test
  @DisplayName("Non-paid settlement lines do not create discrepancies")
  void shouldIgnoreNonPaidSettlementLines() {
    Payment completed = payment(807, "PAY-REC-REV-1", PaymentStatus.COMPLETED, "100.00", "0.00");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(completed));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-REV-1", new BigDecimal("100.00"), "REVERSED", "BT-REV"))));

    assertThat(response.discrepancyCount()).isZero();
    assertThat(response.matchedCount()).isZero();
  }

  @Test
  @DisplayName("One reconciliation event is published for every detected discrepancy")
  void shouldPublishOneEventPerDiscrepancy() {
    Payment failed = payment(808, "PAY-REC-MULTI-1", PaymentStatus.FAILED, "100.00", "0.00");
    Payment completed = payment(809, "PAY-REC-MULTI-2", PaymentStatus.COMPLETED, "100.00", "0.00");
    when(paymentRepository.findForBillerBetween("ELECTROCO", WINDOW_FROM, WINDOW_TO))
        .thenReturn(List.of(failed, completed));

    ReconciliationRunResponse response =
        reconciliationService.runReconciliation(
            new BillerSettlementReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                List.of(
                    new SettlementItem(
                        "PAY-REC-MULTI-1", new BigDecimal("100.00"), "PAID", "BT-M1"),
                    new SettlementItem(
                        "PAY-REC-MULTI-2", new BigDecimal("150.00"), "PAID", "BT-M2"))));

    assertThat(response.discrepancyCount()).isEqualTo(2);
    verify(eventPublisher, times(2))
        .publishEvent(any(ReconciliationDiscrepancyDetectedEvent.class));
  }

  private static Payment payment(
      Integer id, String reference, PaymentStatus status, String billAmount, String feeAmount) {
    Payment payment =
        Payment.initiate(
            reference,
            "idem-" + reference,
            "hash-" + reference,
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal(billAmount),
            new BigDecimal(feeAmount));
    ReflectionTestUtils.setField(payment, "id", id);
    if (status == PaymentStatus.COMPLETED
        || status == PaymentStatus.FAILED
        || status == PaymentStatus.UNKNOWN
        || status == PaymentStatus.REFUNDED) {
      payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
      payment.sendToBiller("BILLER_DISPATCHED");
    }
    switch (status) {
      case COMPLETED -> payment.complete("TX-" + id, "BILLER_CONFIRMED");
      case FAILED ->
          payment.fail("BILLER_REFUSED", "Biller refused", "E_REFUSED", "BILLER_REFUSED");
      case UNKNOWN -> payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");
      case REFUNDED -> {
        payment.fail("BILLER_REFUSED", "Biller refused", "E_REFUSED", "BILLER_REFUSED");
        payment.markHoldReleased();
        payment.refund("REFUND_REQUESTED");
      }
      default -> {
        // Other states are not part of the reconciliation scenarios.
      }
    }
    return payment;
  }
}
