package com.paylink.payment.callback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.CallbackProcessingStatusPort;
import com.paylink.payment.port.PaymentCallbackEvent;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.service.PaymentPersistenceService;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PaymentCallbackEventProcessorTest {

  private PaymentRepository paymentRepository;
  private PaymentPersistenceService persistenceService;
  private WalletPort walletPort;
  private AgentCommissionService agentCommissionService;
  private DailyUsageService dailyUsageService;
  private CallbackProcessingStatusPort statusPort;
  private PaymentCallbackEventProcessor processor;

  @BeforeEach
  void setUp() {
    paymentRepository = mock(PaymentRepository.class);
    persistenceService = mock(PaymentPersistenceService.class);
    walletPort = mock(WalletPort.class);
    agentCommissionService = mock(AgentCommissionService.class);
    dailyUsageService = mock(DailyUsageService.class);
    statusPort = mock(CallbackProcessingStatusPort.class);
    when(persistenceService.save(any(Payment.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    processor =
        new PaymentCallbackEventProcessor(
            paymentRepository,
            persistenceService,
            walletPort,
            agentCommissionService,
            dailyUsageService,
            statusPort);
  }

  private Payment paymentIn(PaymentStatus status) {
    Payment payment =
        Payment.initiate(
            "PAY-1",
            "IDEM-1",
            "HASH-1",
            1,
            1,
            "BILLER",
            "SERVICE",
            "ACCOUNT",
            new BigDecimal("10.00"),
            new BigDecimal("2.00"));
    ReflectionTestUtils.setField(payment, "id", 7);
    payment.holdFunds("HOLD-1", "TEST");
    payment.sendToBiller("TEST");
    if (status == PaymentStatus.UNKNOWN) {
      payment.markUnknown("Inconclusive", "TEST");
    } else if (status == PaymentStatus.COMPLETED) {
      payment.complete("TXN-ORIGINAL", "TEST");
    } else if (status == PaymentStatus.FAILED) {
      payment.fail("REFUSED", "Refused", "REFUSED", "TEST");
    } else if (status == PaymentStatus.REFUNDED) {
      payment.fail("REFUSED", "Refused", "REFUSED", "TEST");
      payment.markHoldReleased();
      payment.refund("TEST");
    }
    return payment;
  }

  private PaymentCallbackEvent event(BillerOutcome outcome) {
    return new PaymentCallbackEvent(
        "E:1", "EXT-1", "PAY-1", outcome, "ERR-1", "Provider declined", null, Instant.now());
  }

  @Test
  void confirmedCallbackCapturesHoldAndCompletesOnlyOnce() {
    Payment payment = paymentIn(PaymentStatus.SENT_TO_BILLER);
    ReflectionTestUtils.setField(payment, "billerTransactionReference", "TXN-ORIGINAL");
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.CONFIRMED));
    processor.apply(event(BillerOutcome.CONFIRMED));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(payment.getBillerTransactionReference()).isEqualTo("TXN-ORIGINAL");
    verify(walletPort, times(1)).captureHold(7);
    verify(agentCommissionService, times(1)).creditOnCompletion(payment);
    verify(statusPort, times(1)).markApplied("E:1");
    verify(statusPort, times(1)).markIgnored("E:1", "CALLBACK_CONFLICTS_WITH_FINAL_STATE");
    verify(walletPort, never()).releaseHold(any());
    verifyNoInteractions(dailyUsageService);
  }

  @Test
  void confirmedCallbackResolvesUnknownState() {
    Payment payment = paymentIn(PaymentStatus.UNKNOWN);
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.CONFIRMED));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    verify(walletPort, times(1)).captureHold(7);
    verify(statusPort).markApplied("E:1");
  }

  @Test
  void refusedCallbackFailsPaymentAndReleasesHoldOnlyOnce() {
    Payment payment = paymentIn(PaymentStatus.SENT_TO_BILLER);
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.REFUSED));
    processor.apply(event(BillerOutcome.REFUSED));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    assertThat(payment.isHoldReleased()).isTrue();
    assertThat(payment.getReasonCode()).isEqualTo("ERR-1");
    verify(walletPort, times(1)).releaseHold(7);
    verify(dailyUsageService, times(1)).recordReleased(1, new BigDecimal("10.00"));
    verify(statusPort, times(1)).markApplied("E:1");
    verify(statusPort, times(1)).markIgnored("E:1", "CALLBACK_CONFLICTS_WITH_FINAL_STATE");
    verify(walletPort, never()).captureHold(any());
    verifyNoInteractions(agentCommissionService);
  }

  @Test
  void acceptedAndUnknownOutcomesNeverTouchWalletOrState() {
    Payment payment = paymentIn(PaymentStatus.SENT_TO_BILLER);
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.ACCEPTED));
    processor.apply(event(BillerOutcome.UNKNOWN));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
    assertThat(payment.isHoldReleased()).isFalse();
    verifyNoInteractions(walletPort, agentCommissionService, dailyUsageService);
    verify(statusPort, times(2)).markApplied("E:1");
  }

  @Test
  void unknownPaymentReferenceDoesNotTriggerFinancialActions() {
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.empty());

    processor.apply(event(BillerOutcome.CONFIRMED));
    processor.apply(event(BillerOutcome.REFUSED));

    verifyNoInteractions(walletPort, agentCommissionService, dailyUsageService);
    verify(statusPort, times(2)).markApplied("E:1");
  }

  @Test
  void conflictingFinalStateIsIgnoredWithoutFinancialActions() {
    Payment payment = paymentIn(PaymentStatus.COMPLETED);
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.REFUSED));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    verifyNoInteractions(walletPort, agentCommissionService, dailyUsageService);
    verify(statusPort).markIgnored("E:1", "CALLBACK_CONFLICTS_WITH_FINAL_STATE");
  }

  @Test
  void confirmedCallbackOnFailedPaymentDoesNotCaptureHoldAgain() {
    Payment payment = paymentIn(PaymentStatus.FAILED);
    when(paymentRepository.findByReferenceForUpdate("PAY-1")).thenReturn(Optional.of(payment));

    processor.apply(event(BillerOutcome.CONFIRMED));

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
    verifyNoInteractions(walletPort, agentCommissionService, dailyUsageService);
    verify(statusPort).markIgnored("E:1", "CALLBACK_CONFLICTS_WITH_FINAL_STATE");
  }
}
