package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.exception.PaymentNotFoundException;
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
import com.paylink.payment.port.WalletPort.CaptureHoldCommand;
import com.paylink.payment.port.WalletPort.HoldFundsCommand;
import com.paylink.payment.port.WalletPort.HoldFundsResult;
import com.paylink.payment.port.WalletPort.ReleaseHoldCommand;
import com.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceFlowTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;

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
            new RequestHashCalculator());

    lenient()
        .when(persistenceService.createInitiatedPayment(any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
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
  @DisplayName("Successful payment holds funds, sends to biller, captures hold, and completes")
  void shouldCompletePaymentWhenBillerConfirms() {
    UUID userId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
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
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
        .thenReturn(new HoldFundsResult(true, "HOLD-001", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "ELC-TX-1", null, null));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(response.billAmount()).isEqualByComparingTo("350.00");
    assertThat(response.fee()).isEqualByComparingTo("0.00");
    assertThat(response.totalAmount()).isEqualByComparingTo("350.00");
    assertThat(response.reference()).isNotBlank();

    ArgumentCaptor<CaptureHoldCommand> captureCaptor =
        ArgumentCaptor.forClass(CaptureHoldCommand.class);
    verify(walletPort).captureHold(captureCaptor.capture());
    assertThat(captureCaptor.getValue().holdReference()).isEqualTo("HOLD-001");
    assertThat(captureCaptor.getValue().amount()).isEqualByComparingTo("350.00");
    verify(walletPort, never()).releaseHold(any());
  }

  @Test
  @DisplayName("Insufficient wallet funds rejects payment and never calls biller")
  void shouldRejectPaymentWhenInsufficientFunds() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-insuff-1",
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-12345",
            new BigDecimal("500.00"));

    when(paymentRepository.findByIdempotencyKey("idem-insuff-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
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
  @DisplayName("Biller refusal transitions SentToBiller -> Failed without auto-refunding in Part 1")
  void shouldFailWithoutAutoRefundingWhenBillerRefuses() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-refused-1",
            UUID.randomUUID(),
            UUID.randomUUID(),
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"));

    when(paymentRepository.findByIdempotencyKey("idem-refused-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
        .thenReturn(new HoldFundsResult(true, "HOLD-AQUA-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(
                BillerOutcome.REFUSED, null, "AQUA_OVERPAYMENT", "Amount exceeds bill balance"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(response.reasonCode()).isEqualTo("BILLER_REFUSED");
    verify(walletPort, never()).releaseHold(any());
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
            UUID.randomUUID(),
            UUID.randomUUID(),
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"),
            new BigDecimal("0.00"));
    failedPayment.holdFunds("HOLD-AQUA-1", "WALLET_HOLD_CONFIRMED");
    failedPayment.sendToBiller("BILLER_DISPATCHED");
    failedPayment.fail("BILLER_REFUSED", "Amount exceeds bill balance", "E_OVER", "BILLER_REFUSED");

    when(paymentRepository.findById(failedPayment.getId())).thenReturn(Optional.of(failedPayment));

    PaymentResponse response =
        paymentService.releaseHoldForFailedPayment(failedPayment.getId(), "HOLD_RELEASED");

    assertThat(response.status()).isEqualTo(PaymentStatus.REFUNDED);

    ArgumentCaptor<ReleaseHoldCommand> releaseCaptor =
        ArgumentCaptor.forClass(ReleaseHoldCommand.class);
    verify(walletPort).releaseHold(releaseCaptor.capture());
    assertThat(releaseCaptor.getValue().holdReference()).isEqualTo("HOLD-AQUA-1");
    assertThat(releaseCaptor.getValue().amount()).isEqualByComparingTo("120.00");
  }

  @Test
  @DisplayName("Biller exception/timeout transitions SentToBiller -> Unknown without auto-refund")
  void shouldTransitionToUnknownWhenBillerThrowsRuntimeException() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-timeout-ex-1",
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("200.00"));

    when(paymentRepository.findByIdempotencyKey("idem-timeout-ex-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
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
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("200.00"));

    when(paymentRepository.findByIdempotencyKey("idem-unknown-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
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
            UUID.randomUUID(),
            UUID.randomUUID(),
            "TOPUPNET",
            "MOBILE_TOPUP",
            "01012345678",
            new BigDecimal("100.00"));

    when(paymentRepository.findByIdempotencyKey("idem-topup-1")).thenReturn(Optional.empty());
    when(walletPort.holdFunds(any(HoldFundsCommand.class)))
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
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-111",
            new BigDecimal("150.00"),
            new BigDecimal("0.00"));
    payment.holdFunds("HOLD-L1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.complete("ELC-L1", "BILLER_CONFIRMED");

    UUID paymentId = payment.getId();
    when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
    when(paymentRepository.findByReference("PAY-LOOKUP-1")).thenReturn(Optional.of(payment));

    PaymentResponse byId = paymentService.getPaymentById(paymentId);
    PaymentResponse byRef = paymentService.getPaymentByReference("PAY-LOOKUP-1");
    PaymentStatusResponse status = paymentService.getPaymentStatusByReference("PAY-LOOKUP-1");

    assertThat(byId.reference()).isEqualTo("PAY-LOOKUP-1");
    assertThat(byRef.id()).isEqualTo(paymentId);
    assertThat(status.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(status.transitions()).hasSize(4);
  }

  @Test
  @DisplayName("Throws PaymentNotFoundException when payment does not exist")
  void shouldThrowPaymentNotFoundWhenMissing() {
    UUID missingId = UUID.randomUUID();
    when(paymentRepository.findById(missingId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> paymentService.getPaymentById(missingId))
        .isInstanceOf(PaymentNotFoundException.class);
  }
}
