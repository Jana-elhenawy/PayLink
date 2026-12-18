package com.paylink.payment.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: the Payment aggregate persists unknown-payment recovery tracking fields. */
class PaymentRecoveryTrackingTest {

  private static final Instant ATTEMPT_AT = Instant.parse("2026-12-15T10:01:00Z");

  private static Payment newPayment() {
    Payment payment =
        Payment.initiate(
            "PAY-TRACK-1",
            "idem-track-1",
            "hash-track-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"));
    ReflectionTestUtils.setField(payment, "id", 401);
    payment.holdFunds("HOLD-TRACK-1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    return payment;
  }

  @Test
  @DisplayName("Entering UNKNOWN schedules the first recovery check one minute later")
  void shouldScheduleFirstRecoveryCheckWhenEnteringUnknown() {
    Payment payment = newPayment();

    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    assertThat(payment.getRetryCount()).isZero();
    assertThat(payment.getLastRetryAt()).isNull();
    assertThat(payment.isReconciliationRequired()).isFalse();
    assertThat(payment.getNextRetryAt()).isEqualTo(payment.getUnknownSince().plusSeconds(60));
  }

  @Test
  @DisplayName("Recording a failed status check increments retryCount and stores both timestamps")
  void shouldRecordRetryAttempt() {
    Payment payment = newPayment();
    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");

    payment.recordRetryAttempt(ATTEMPT_AT, ATTEMPT_AT.plusSeconds(300));

    assertThat(payment.getRetryCount()).isEqualTo(1);
    assertThat(payment.getLastRetryAt()).isEqualTo(ATTEMPT_AT);
    assertThat(payment.getNextRetryAt()).isEqualTo(ATTEMPT_AT.plusSeconds(300));
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
  }

  @Test
  @DisplayName("Marking reconciliationRequired clears the retry schedule and keeps UNKNOWN")
  void shouldFlagReconciliationRequiredWithoutChangingStatus() {
    Payment payment = newPayment();
    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");
    payment.recordRetryAttempt(ATTEMPT_AT, ATTEMPT_AT.plusSeconds(300));

    payment.markReconciliationRequired();

    assertThat(payment.isReconciliationRequired()).isTrue();
    assertThat(payment.getNextRetryAt()).isNull();
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
  }

  @Test
  @DisplayName("Resolving an UNKNOWN payment clears its pending retry schedule")
  void shouldClearRetryScheduleWhenUnknownIsResolved() {
    Payment payment = newPayment();
    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");
    payment.recordRetryAttempt(ATTEMPT_AT, ATTEMPT_AT.plusSeconds(300));

    payment.complete("ELC-RECOVERY-1", "RECOVERY_BILLER_CONFIRMED");

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(payment.getNextRetryAt()).isNull();
    assertThat(payment.getBillerTransactionReference()).isEqualTo("ELC-RECOVERY-1");
  }
}
