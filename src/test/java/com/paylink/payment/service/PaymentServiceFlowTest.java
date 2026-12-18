package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.fraud.PaymentValidationChain;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import com.paylink.payment.port.FeeCalculationPort;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.port.WalletPort.HoldFundsResult;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PaymentServiceFlowTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private PaymentValidationChain validationChain;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageService dailyUsageService;

  private FeeCalculationPort stubFeeCalculationPort;
  private PaymentService paymentService;

  @BeforeEach
  void setUp() {
    stubFeeCalculationPort = new StubFeeCalculationAdapter();
    paymentService =
        new PaymentService(
            paymentRepository,
            persistenceService,
            walletPort,
            billerPort,
            stubFeeCalculationPort,
            validationChain,
            agentCommissionService,
            dailyUsageService,
            new RequestHashCalculator());

    AtomicInteger idSequence = new AtomicInteger(100);
    lenient()
        .when(persistenceService.createInitiatedPayment(any()))
        .thenAnswer(
            invocation -> {
              Payment payment = invocation.getArgument(0);
              ReflectionTestUtils.setField(payment, "id", idSequence.incrementAndGet());
              return payment;
            });
    lenient()
        .when(persistenceService.save(any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    lenient()
        .when(persistenceService.executeInTransaction(any()))
        .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
  }

  @Test
  @DisplayName(
      "Bill inquiry returns bill amount, stubbed zero fee, and total without creating payment")
  void shouldInquireBillWithStubbedZeroFee() {
    when(billerPort.inquire(any(BillerInquiryCommand.class)))
        .thenReturn(
            new BillerInquiryResult(
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-12345",
                new BigDecimal("350.00"),
                "INQ-9001",
                true,
                null,
                null));

    BillInquiryResponse response =
        paymentService.inquireBill(
            new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", "MTR-12345", null));

    assertThat(response.billAmount()).isEqualByComparingTo("350.00");
    assertThat(response.fee()).isEqualByComparingTo("0.00");
    assertThat(response.totalAmount()).isEqualByComparingTo("350.00");
    assertThat(response.currency()).isEqualTo("EGP");
    assertThat(response.billerReference()).isEqualTo("INQ-9001");
    verifyNoInteractions(walletPort, paymentRepository, persistenceService);
  }

  @Test
  @DisplayName(
      "Successful payment persists INITIATED first, holds funds with paymentId, sends to biller,"
          + " captures hold, and completes")
  void shouldCompletePaymentWhenBillerConfirms() {
    Integer userId = 1;
    Integer walletId = 10;
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-happy-1",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-12345",
            new BigDecimal("350.00"));

    when(paymentRepository.findByIdempotencyKey("idem-happy-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(eq(walletId), eq(101), eq(new BigDecimal("350.00"))))
        .thenReturn(new HoldFundsResult(true, "HOLD-001", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "ELC-TX-1", null, null));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.id()).isEqualTo(101);
    assertThat(response.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(response.billAmount()).isEqualByComparingTo("350.00");
    assertThat(response.fee()).isEqualByComparingTo("0.00");
    assertThat(response.totalAmount()).isEqualByComparingTo("350.00");
    assertThat(response.reference()).isNotBlank();

    InOrder order = inOrder(persistenceService, walletPort, billerPort);
    order.verify(persistenceService).createInitiatedPayment(any(Payment.class));
    order.verify(walletPort).holdFunds(walletId, 101, new BigDecimal("350.00"));
    order.verify(billerPort).submitPayment(any(BillerPaymentCommand.class));
    order.verify(walletPort).captureHold(101);
    verify(walletPort, never()).releaseHold(any());
  }

  @Test
  @DisplayName("Insufficient wallet funds rejects payment and never calls biller")
  void shouldRejectPaymentWhenInsufficientFunds() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-insuff-1",
            2,
            20,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-12345",
            new BigDecimal("500.00"));

    when(paymentRepository.findByIdempotencyKey("idem-insuff-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(20, 101, new BigDecimal("500.00")))
        .thenReturn(
            new HoldFundsResult(
                false, null, "INSUFFICIENT_FUNDS", "Available wallet balance is insufficient"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.REJECTED);
    assertThat(response.reasonCode()).isEqualTo("INSUFFICIENT_FUNDS");
    verifyNoInteractions(billerPort);
    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
  }

  @Test
  @DisplayName(
      "Biller refusal transitions SentToBiller -> Failed and immediately releases the held funds")
  void shouldFailAndReleaseHoldWhenBillerRefuses() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-refused-1", 3, 30, "AQUACO", "WATER_BILL", "ACC-77", new BigDecimal("120.00"));

    when(paymentRepository.findByIdempotencyKey("idem-refused-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(30, 101, new BigDecimal("120.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-AQUA-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(
                BillerOutcome.REFUSED, null, "AQUA_OVERPAYMENT", "Amount exceeds bill balance"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(response.reasonCode()).isEqualTo("BILLER_REFUSED");
    verify(walletPort).releaseHold(101);
    verify(walletPort, never()).captureHold(any());
  }

  @Test
  @DisplayName(
      "Modular hold release transitions Failed -> Refunded and calls WalletPort.releaseHold")
  void shouldReleaseHoldAndTransitionFailedToRefunded() {
    Payment failedPayment =
        Payment.initiate(
            "PAY-FAIL-1",
            "idem-fail-1",
            "hash-fail-1",
            4,
            40,
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"),
            new BigDecimal("0.00"));
    ReflectionTestUtils.setField(failedPayment, "id", 777);
    failedPayment.holdFunds("HOLD-AQUA-1", "WALLET_HOLD_CONFIRMED");
    failedPayment.sendToBiller("BILLER_DISPATCHED");
    failedPayment.fail("BILLER_REFUSED", "Amount exceeds bill balance", "E_OVER", "BILLER_REFUSED");

    when(paymentRepository.findById(777)).thenReturn(Optional.of(failedPayment));

    PaymentResponse response = paymentService.releaseHoldForFailedPayment(777, "HOLD_RELEASED");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);
    verify(walletPort).releaseHold(777);
  }

  @Test
  @DisplayName("Calling releaseHoldForFailedPayment twice records daily usage release only once")
  void shouldRecordDailyUsageReleaseOnlyOnceWhenHoldReleaseIsRepeated() {
    Payment failedPayment =
        Payment.initiate(
            "PAY-FAIL-2",
            "idem-fail-2",
            "hash-fail-2",
            4,
            40,
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"),
            new BigDecimal("0.00"));
    ReflectionTestUtils.setField(failedPayment, "id", 778);
    failedPayment.holdFunds("HOLD-AQUA-2", "WALLET_HOLD_CONFIRMED");
    failedPayment.sendToBiller("BILLER_DISPATCHED");
    failedPayment.fail("BILLER_REFUSED", "Amount exceeds bill balance", "E_OVER", "BILLER_REFUSED");

    when(paymentRepository.findById(778)).thenReturn(Optional.of(failedPayment));

    PaymentResponse response = paymentService.releaseHoldForFailedPayment(778, "HOLD_RELEASED");
    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);

    assertThatThrownBy(() -> paymentService.releaseHoldForFailedPayment(778, "HOLD_RELEASED"))
        .isInstanceOf(InvalidPaymentStateTransitionException.class);

    verify(walletPort, times(1)).releaseHold(778);
    verify(dailyUsageService, times(1)).recordReleased(4, new BigDecimal("120.00"));
  }

  @Test
  @DisplayName("Biller exception/timeout transitions SentToBiller -> Unknown without auto-refund")
  void shouldTransitionToUnknownWhenBillerThrowsRuntimeException() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-timeout-ex-1",
            5,
            50,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("200.00"));

    when(paymentRepository.findByIdempotencyKey("idem-timeout-ex-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(50, 101, new BigDecimal("200.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-EXC-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenThrow(new IllegalStateException("Read timed out"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.UNKNOWN);
    verify(walletPort, never()).releaseHold(any());
    verify(walletPort, never()).captureHold(any());
  }

  @Test
  @DisplayName("Biller timeout/unknown keeps payment in Unknown and never automatically refunds")
  void shouldKeepFundsHeldWhenBillerOutcomeIsUnknown() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-unknown-1",
            6,
            60,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("200.00"));

    when(paymentRepository.findByIdempotencyKey("idem-unknown-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(60, 101, new BigDecimal("200.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-UNK-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.UNKNOWN, null, null, "Biller timed out"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.UNKNOWN);
    verify(walletPort, never()).releaseHold(any());
    verify(walletPort, never()).captureHold(any());
  }

  @Test
  @DisplayName("TopUpNet ACCEPTED remains pending in SentToBiller and never Completed")
  void shouldRemainPendingInSentToBillerWhenTopUpNetAccepts() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-topup-1",
            7,
            70,
            "TOPUPNET",
            "MOBILE_TOPUP",
            "01012345678",
            new BigDecimal("100.00"));

    when(paymentRepository.findByIdempotencyKey("idem-topup-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(70, 101, new BigDecimal("100.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-TOP-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.ACCEPTED, "TOP-REQ-1", null, null));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
    verify(walletPort, never()).captureHold(any());
    verify(walletPort, never()).releaseHold(any());
  }

  @Test
  @DisplayName("Retrieves payment by ID, by reference, and payment status with transition history")
  void shouldRetrievePaymentByIdAndReferenceAndStatus() {
    Payment payment =
        Payment.initiate(
            "PAY-LOOKUP-1",
            "idem-lookup-1",
            "hash-lookup-1",
            8,
            80,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-111",
            new BigDecimal("150.00"),
            new BigDecimal("0.00"));
    ReflectionTestUtils.setField(payment, "id", 888);
    payment.holdFunds("HOLD-L1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.complete("ELC-L1", "BILLER_CONFIRMED");

    when(paymentRepository.findById(888)).thenReturn(Optional.of(payment));
    when(paymentRepository.findByReference("PAY-LOOKUP-1")).thenReturn(Optional.of(payment));

    PaymentResponse byId = paymentService.getPaymentById(888);
    PaymentResponse byRef = paymentService.getPaymentByReference("PAY-LOOKUP-1");
    PaymentStatusResponse status = paymentService.getPaymentStatusByReference("PAY-LOOKUP-1");

    assertThat(byId.reference()).isEqualTo("PAY-LOOKUP-1");
    assertThat(byRef.id()).isEqualTo(888);
    assertThat(status.id()).isEqualTo(888);
    assertThat(status.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(status.transitions()).hasSize(4);
  }

  @Test
  @DisplayName("Throws PaymentNotFoundException when payment does not exist")
  void shouldThrowPaymentNotFoundWhenMissing() {
    when(paymentRepository.findById(9999)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> paymentService.getPaymentById(9999))
        .isInstanceOf(PaymentNotFoundException.class);
  }
}
