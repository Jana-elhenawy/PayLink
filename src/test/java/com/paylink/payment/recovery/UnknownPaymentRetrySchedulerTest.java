package com.paylink.payment.recovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: the @Scheduled job scans due UNKNOWN payments and isolates failures. */
@ExtendWith(MockitoExtension.class)
class UnknownPaymentRetrySchedulerTest {

  private static final Instant NOW = Instant.parse("2026-12-15T10:30:00Z");

  @Mock private PaymentRepository paymentRepository;
  @Mock private UnknownPaymentRecoveryService recoveryService;

  private UnknownPaymentRetryScheduler scheduler;

  @BeforeEach
  void setUp() {
    scheduler =
        new UnknownPaymentRetryScheduler(
            paymentRepository, recoveryService, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  @DisplayName("Every due UNKNOWN payment is handed to the recovery service")
  void shouldProcessEveryDueUnknownPayment() {
    Payment first = payment(601, "PAY-SCH-601");
    Payment second = payment(602, "PAY-SCH-602");
    when(paymentRepository.findRecoverablePayments(PaymentStatus.UNKNOWN, NOW))
        .thenReturn(List.of(first, second));
    when(recoveryService.recoverPayment(601)).thenReturn(RecoveryOutcome.CONFIRMED);
    when(recoveryService.recoverPayment(602)).thenReturn(RecoveryOutcome.RETRY_SCHEDULED);

    int processed = scheduler.retryDueUnknownPayments();

    assertThat(processed).isEqualTo(2);
    verify(recoveryService).recoverPayment(601);
    verify(recoveryService).recoverPayment(602);
  }

  @Test
  @DisplayName("A single failing payment does not stop the rest of the batch")
  void shouldContinueAfterSinglePaymentFailure() {
    Payment first = payment(601, "PAY-SCH-601");
    Payment second = payment(602, "PAY-SCH-602");
    when(paymentRepository.findRecoverablePayments(PaymentStatus.UNKNOWN, NOW))
        .thenReturn(List.of(first, second));
    when(recoveryService.recoverPayment(601)).thenThrow(new IllegalStateException("boom"));
    when(recoveryService.recoverPayment(602)).thenReturn(RecoveryOutcome.CONFIRMED);

    int processed = scheduler.retryDueUnknownPayments();

    assertThat(processed).isEqualTo(1);
    verify(recoveryService).recoverPayment(601);
    verify(recoveryService).recoverPayment(602);
  }

  private static Payment payment(Integer id, String reference) {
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
            new BigDecimal("100.00"),
            new BigDecimal("2.50"));
    ReflectionTestUtils.setField(payment, "id", id);
    return payment;
  }
}
