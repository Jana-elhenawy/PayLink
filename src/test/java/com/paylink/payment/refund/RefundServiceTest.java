package com.paylink.payment.refund;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.dto.RefundResponse;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.event.PaymentRefundedEvent;
import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.refund.entity.RefundRecord;
import com.paylink.payment.refund.repository.RefundRecordRepository;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: Failed -> Refunded orchestration with idempotent hold release. */
@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

  @Mock private PaymentRepository paymentRepository;
  @Mock private RefundRecordRepository refundRecordRepository;
  @Mock private WalletPort walletPort;
  @Mock private DailyUsageService dailyUsageService;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RefundService refundService;

  @BeforeEach
  void setUp() {
    refundService =
        new RefundService(
            paymentRepository,
            refundRecordRepository,
            walletPort,
            dailyUsageService,
            new PaymentLifecycleEventPublisher(eventPublisher),
            Clock.fixed(NOW, ZoneOffset.UTC));
    lenient()
        .when(paymentRepository.save(any(Payment.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    lenient()
        .when(refundRecordRepository.save(any(RefundRecord.class)))
        .thenAnswer(
            invocation -> {
              RefundRecord record = invocation.getArgument(0);
              ReflectionTestUtils.setField(record, "id", 55);
              return record;
            });
  }

  @Test
  @DisplayName("A FAILED payment is refunded once, releasing the hold and recording the refund")
  void shouldRefundFailedPaymentAndReleaseHoldOnce() {
    Payment failed = failedPayment(701, "PAY-REF-701");
    when(paymentRepository.findById(701)).thenReturn(Optional.of(failed));

    RefundResponse response = refundService.refundPayment(701, "Biller definitively refused");

    assertThat(response.paymentId()).isEqualTo(701);
    assertThat(response.paymentReference()).isEqualTo("PAY-REF-701");
    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(response.refundedAmount()).isEqualByComparingTo("122.50");
    assertThat(response.reason()).isEqualTo("Biller definitively refused");
    assertThat(failed.getStatus()).isEqualTo(PaymentStatus.REFUNDED);

    verify(walletPort).releaseHold(701);
    verify(dailyUsageService).recordReleased(1, new BigDecimal("120.00"));
    verify(eventPublisher).publishEvent(any(PaymentRefundedEvent.class));
  }

  @Test
  @DisplayName(
      "A payment refused synchronously with its hold already released refunds without a duplicate"
          + " release")
  void shouldNotReleaseHoldAgainWhenSynchronousRefusalAlreadyReleasedIt() {
    Payment failed = failedPayment(706, "PAY-REF-706");
    failed.markHoldReleased();
    when(paymentRepository.findById(706)).thenReturn(Optional.of(failed));

    RefundResponse response = refundService.refundPayment(706, "Refund after synchronous refusal");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(failed.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    verify(walletPort, never()).releaseHold(any());
    verify(dailyUsageService, never()).recordReleased(any(), any());
    verify(eventPublisher).publishEvent(any(PaymentRefundedEvent.class));
  }

  @Test
  @DisplayName(
      "refundFailedPayment does not release daily usage again when the hold was already released")
  void shouldNotReleaseDailyUsageAgainWhenHoldAlreadyReleasedDuringRefundFailedPayment() {
    Payment failed = failedPayment(707, "PAY-REF-707");
    failed.markHoldReleased();

    RefundResponse response =
        refundService.refundFailedPayment(failed, "Refund after synchronous refusal");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(failed.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    verify(walletPort, never()).releaseHold(any());
    verify(dailyUsageService, never()).recordReleased(any(), any());
  }

  @Test
  @DisplayName("A repeated refund returns the existing record without releasing the hold again")
  void shouldBeIdempotentOnRepeatedRefund() {
    Payment refunded = refundedPayment(702, "PAY-REF-702");
    RefundRecord existing =
        RefundRecord.create(
            702, "PAY-REF-702", new BigDecimal("122.50"), "Previous refund", NOW.minusSeconds(60));
    when(paymentRepository.findById(702)).thenReturn(Optional.of(refunded));
    when(refundRecordRepository.findByPaymentId(702)).thenReturn(Optional.of(existing));

    RefundResponse response = refundService.refundPayment(702, "Duplicate request");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(response.refundedAmount()).isEqualByComparingTo("122.50");
    assertThat(response.reason()).isEqualTo("Previous refund");
    verify(walletPort, never()).releaseHold(any());
    verify(paymentRepository, never()).save(any());
    verifyNoInteractions(dailyUsageService, eventPublisher);
  }

  @Test
  @DisplayName("Refunding an UNKNOWN payment is rejected with HTTP 409 and releases nothing")
  void shouldRejectRefundForUnknownPayment() {
    Payment unknown = unknownPayment(703, "PAY-REF-703");
    when(paymentRepository.findById(703)).thenReturn(Optional.of(unknown));

    assertThatThrownBy(() -> refundService.refundPayment(703, "Too early"))
        .isInstanceOf(InvalidPaymentStateTransitionException.class)
        .satisfies(
            ex ->
                assertThat(((InvalidPaymentStateTransitionException) ex).getStatus())
                    .isEqualTo(HttpStatus.CONFLICT));

    assertThat(unknown.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
    verifyNoInteractions(walletPort, dailyUsageService, eventPublisher);
  }

  @Test
  @DisplayName("Refunding a COMPLETED payment is rejected with HTTP 409 and releases nothing")
  void shouldRejectRefundForCompletedPayment() {
    Payment completed = completedPayment(704, "PAY-REF-704");
    when(paymentRepository.findById(704)).thenReturn(Optional.of(completed));

    assertThatThrownBy(() -> refundService.refundPayment(704, "Not allowed"))
        .isInstanceOf(InvalidPaymentStateTransitionException.class)
        .satisfies(
            ex ->
                assertThat(((InvalidPaymentStateTransitionException) ex).getStatus())
                    .isEqualTo(HttpStatus.CONFLICT));

    assertThat(completed.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    verifyNoInteractions(walletPort, dailyUsageService, eventPublisher);
  }

  @Test
  @DisplayName("Refunding a missing payment throws PaymentNotFoundException")
  void shouldRejectRefundForMissingPayment() {
    when(paymentRepository.findById(999)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> refundService.refundPayment(999, "Missing"))
        .isInstanceOf(PaymentNotFoundException.class);

    verifyNoInteractions(walletPort, dailyUsageService, eventPublisher);
  }

  @Test
  @DisplayName("A payment already REFUNDED before Part 3 still answers idempotently")
  void shouldAnswerIdempotentlyForPreviouslyRefundedPaymentWithoutRecord() {
    Payment refunded = refundedPayment(705, "PAY-REF-705");
    when(paymentRepository.findById(705)).thenReturn(Optional.of(refunded));

    RefundResponse response = refundService.refundPayment(705, "Manual retry");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(response.refundedAmount()).isEqualByComparingTo("122.50");
    verify(walletPort, never()).releaseHold(any());
  }

  private static Payment basePayment(Integer id, String reference) {
    Payment payment =
        Payment.initiate(
            reference,
            "idem-" + reference,
            "hash-" + reference,
            1,
            10,
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"),
            new BigDecimal("2.50"));
    ReflectionTestUtils.setField(payment, "id", id);
    return payment;
  }

  private static Payment failedPayment(Integer id, String reference) {
    Payment payment = basePayment(id, reference);
    payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.fail("BILLER_REFUSED", "Biller refused", "E_REFUSED", "BILLER_REFUSED");
    return payment;
  }

  private static Payment refundedPayment(Integer id, String reference) {
    Payment payment = failedPayment(id, reference);
    payment.refund("HOLD_RELEASED");
    return payment;
  }

  private static Payment unknownPayment(Integer id, String reference) {
    Payment payment = basePayment(id, reference);
    payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.markUnknown("Biller timed out", "BILLER_OUTCOME_UNKNOWN");
    return payment;
  }

  private static Payment completedPayment(Integer id, String reference) {
    Payment payment = basePayment(id, reference);
    payment.holdFunds("HOLD-" + id, "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.complete("TX-" + id, "BILLER_CONFIRMED");
    return payment;
  }
}
