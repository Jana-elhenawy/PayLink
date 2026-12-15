package com.paylink.payment.recovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.model.RecoveryBackoffPolicy;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerStatusQuery;
import com.paylink.payment.port.BillerStatusResult;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.refund.RefundService;
import com.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: scheduled recovery of UNKNOWN payments against the biller status endpoint. */
@ExtendWith(MockitoExtension.class)
class UnknownPaymentRecoveryServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-15T10:30:00Z");
  private static final Instant PAST = Instant.parse("2026-12-15T10:00:00Z");

  @Mock private PaymentRepository paymentRepository;
  @Mock private BillerPort billerPort;
  @Mock private WalletPort walletPort;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private RefundService refundService;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UnknownPaymentRecoveryService recoveryService;

  @BeforeEach
  void setUp() {
    recoveryService =
        new UnknownPaymentRecoveryService(
            paymentRepository,
            billerPort,
            walletPort,
            agentCommissionService,
            refundService,
            new PaymentLifecycleEventPublisher(eventPublisher),
            new RecoveryBackoffPolicy(),
            Clock.fixed(NOW, ZoneOffset.UTC));
    lenient()
        .when(paymentRepository.save(any(Payment.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Biller CONFIRMED captures the hold, completes the payment, and credits commission")
  void shouldCompleteUnknownPaymentWhenBillerConfirms() {
    Payment payment = unknownPayment(601, "PAY-REC-601", 7, 70);
    when(paymentRepository.findById(601)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenReturn(new BillerStatusResult(BillerOutcome.CONFIRMED, "ELC-REC-1", null, null, NOW));

    RecoveryOutcome outcome = recoveryService.recoverPayment(601);

    ArgumentCaptor<BillerStatusQuery> queryCaptor =
        ArgumentCaptor.forClass(BillerStatusQuery.class);
    verify(billerPort).checkPaymentStatus(queryCaptor.capture());
    assertThat(queryCaptor.getValue())
        .isEqualTo(
            new BillerStatusQuery("PAY-REC-601", "ELECTROCO", "ELECTRICITY_BILL", "MTR-1", null));
    assertThat(outcome).isEqualTo(RecoveryOutcome.CONFIRMED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(payment.getBillerTransactionReference()).isEqualTo("ELC-REC-1");
    assertThat(payment.getNextRetryAt()).isNull();
    verify(walletPort).captureHold(601);
    verify(walletPort, never()).releaseHold(any());
    verify(agentCommissionService).creditOnCompletion(payment);
    verify(eventPublisher).publishEvent(any(PaymentCompletedEvent.class));
    verifyNoInteractions(refundService);
  }

  @Test
  @DisplayName("Biller REFUSED fails the payment and releases the hold through the refund flow")
  void shouldFailAndRefundUnknownPaymentWhenBillerRefuses() {
    Payment payment = unknownPayment(602, "PAY-REC-602", null, null);
    when(paymentRepository.findById(602)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenReturn(
            new BillerStatusResult(
                BillerOutcome.REFUSED, null, "AQUA_REFUSED", "Biller definitively refused", NOW));

    RecoveryOutcome outcome = recoveryService.recoverPayment(602);

    assertThat(outcome).isEqualTo(RecoveryOutcome.REFUSED_AND_REFUNDED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(payment.getNextRetryAt()).isNull();

    ArgumentCaptor<Payment> refundedPayment = ArgumentCaptor.forClass(Payment.class);
    verify(refundService)
        .refundFailedPayment(refundedPayment.capture(), eq("BILLER_REFUSED_ON_RETRY"));
    assertThat(refundedPayment.getValue().getStatus()).isEqualTo(PaymentStatus.FAILED);

    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
    verify(agentCommissionService, never()).creditOnCompletion(any());
    verify(eventPublisher).publishEvent(any(PaymentFailedEvent.class));
  }

  @Test
  @DisplayName(
      "First inconclusive check schedules attempt 2 five minutes later without touching funds")
  void shouldScheduleSecondAttemptAfterFirstInconclusiveCheck() {
    Payment payment = unknownPayment(603, "PAY-REC-603", null, null);
    when(paymentRepository.findById(603)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenReturn(BillerStatusResult.unknown("Biller still pending"));

    RecoveryOutcome outcome = recoveryService.recoverPayment(603);

    assertThat(outcome).isEqualTo(RecoveryOutcome.RETRY_SCHEDULED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    assertThat(payment.getRetryCount()).isEqualTo(1);
    assertThat(payment.getLastRetryAt()).isEqualTo(NOW);
    assertThat(payment.getNextRetryAt()).isEqualTo(NOW.plusSeconds(300));
    assertThat(payment.isReconciliationRequired()).isFalse();
    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
    verifyNoInteractions(agentCommissionService, refundService);
  }

  @Test
  @DisplayName("Second inconclusive check schedules attempt 3 fifteen minutes later")
  void shouldScheduleThirdAttemptAfterSecondInconclusiveCheck() {
    Payment payment = unknownPayment(604, "PAY-REC-604", null, null);
    payment.recordRetryAttempt(PAST, PAST);
    when(paymentRepository.findById(604)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenReturn(new BillerStatusResult(BillerOutcome.UNKNOWN, null, null, "pending", NOW));

    RecoveryOutcome outcome = recoveryService.recoverPayment(604);

    assertThat(outcome).isEqualTo(RecoveryOutcome.RETRY_SCHEDULED);
    assertThat(payment.getRetryCount()).isEqualTo(2);
    assertThat(payment.getNextRetryAt()).isEqualTo(NOW.plusSeconds(900));
    assertThat(payment.isReconciliationRequired()).isFalse();
  }

  @Test
  @DisplayName("Third inconclusive check flags reconciliationRequired and never auto-refunds")
  void shouldFlagReconciliationRequiredAfterThreeRetries() {
    Payment payment = unknownPayment(605, "PAY-REC-605", null, null);
    payment.recordRetryAttempt(PAST, PAST);
    payment.recordRetryAttempt(PAST, PAST);
    when(paymentRepository.findById(605)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenReturn(new BillerStatusResult(BillerOutcome.UNKNOWN, null, null, "pending", NOW));

    RecoveryOutcome outcome = recoveryService.recoverPayment(605);

    assertThat(outcome).isEqualTo(RecoveryOutcome.RETRIES_EXHAUSTED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    assertThat(payment.getRetryCount()).isEqualTo(RecoveryBackoffPolicy.MAX_RETRIES);
    assertThat(payment.isReconciliationRequired()).isTrue();
    assertThat(payment.getNextRetryAt()).isNull();
    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
    verifyNoInteractions(agentCommissionService, refundService);
  }

  @Test
  @DisplayName("A payment whose nextRetryAt is still in the future is skipped")
  void shouldSkipPaymentThatIsNotDueYet() {
    Payment payment = unknownPayment(606, "PAY-REC-606", null, null);
    payment.recordRetryAttempt(PAST, NOW.plusSeconds(600));
    when(paymentRepository.findById(606)).thenReturn(Optional.of(payment));

    RecoveryOutcome outcome = recoveryService.recoverPayment(606);

    assertThat(outcome).isEqualTo(RecoveryOutcome.SKIPPED);
    assertThat(payment.getRetryCount()).isEqualTo(1);
    verifyNoInteractions(billerPort, walletPort, agentCommissionService, refundService);
  }

  @Test
  @DisplayName("A non-UNKNOWN payment is skipped and never re-queried")
  void shouldSkipPaymentThatIsNoLongerUnknown() {
    Payment payment = failedPayment(607, "PAY-REC-607");
    when(paymentRepository.findById(607)).thenReturn(Optional.of(payment));

    RecoveryOutcome outcome = recoveryService.recoverPayment(607);

    assertThat(outcome).isEqualTo(RecoveryOutcome.SKIPPED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    verifyNoInteractions(billerPort, walletPort, agentCommissionService, refundService);
  }

  @Test
  @DisplayName("A payment already flagged for reconciliation is not queried again")
  void shouldSkipPaymentAlreadyFlaggedForReconciliation() {
    Payment payment = unknownPayment(608, "PAY-REC-608", null, null);
    payment.markReconciliationRequired();
    when(paymentRepository.findById(608)).thenReturn(Optional.of(payment));

    RecoveryOutcome outcome = recoveryService.recoverPayment(608);

    assertThat(outcome).isEqualTo(RecoveryOutcome.SKIPPED);
    verifyNoInteractions(billerPort, walletPort, agentCommissionService, refundService);
  }

  @Test
  @DisplayName("A biller transport error is treated as UNKNOWN and never refunds held funds")
  void shouldTreatBillerFailureAsUnknownOutcome() {
    Payment payment = unknownPayment(609, "PAY-REC-609", null, null);
    when(paymentRepository.findById(609)).thenReturn(Optional.of(payment));
    when(billerPort.checkPaymentStatus(any(BillerStatusQuery.class)))
        .thenThrow(new IllegalStateException("Read timed out"));

    RecoveryOutcome outcome = recoveryService.recoverPayment(609);

    assertThat(outcome).isEqualTo(RecoveryOutcome.RETRY_SCHEDULED);
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    assertThat(payment.getRetryCount()).isEqualTo(1);
    assertThat(payment.getNextRetryAt()).isEqualTo(NOW.plusSeconds(300));
    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
  }

  private static Payment unknownPayment(
      Integer id, String reference, Integer agentId, Integer agentWalletId) {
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
            new BigDecimal("2.50"),
            agentId,
            agentWalletId);
    ReflectionTestUtils.setField(payment, "id", id);
    payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");
    ReflectionTestUtils.setField(payment, "nextRetryAt", PAST);
    return payment;
  }

  private static Payment failedPayment(Integer id, String reference) {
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
    payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.fail("BILLER_REFUSED", "Biller refused", "E_REFUSED", "BILLER_REFUSED");
    return payment;
  }
}
