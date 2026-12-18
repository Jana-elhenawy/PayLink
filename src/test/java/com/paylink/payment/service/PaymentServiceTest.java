package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.exception.BillInquiryException;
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
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private FeeCalculationPort feeCalculationPort;
  @Mock private PaymentValidationChain validationChain;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageService dailyUsageService;

  private PaymentService paymentService;
  private AtomicReference<Payment> storedPayment;

  @BeforeEach
  void setUp() {
    paymentService =
        new PaymentService(
            paymentRepository,
            persistenceService,
            walletPort,
            billerPort,
            feeCalculationPort,
            validationChain,
            agentCommissionService,
            dailyUsageService,
            new RequestHashCalculator());

    storedPayment = new AtomicReference<>();
    AtomicInteger idSequence = new AtomicInteger(100);
    lenient()
        .when(persistenceService.createInitiatedPayment(any()))
        .thenAnswer(
            invocation -> {
              Payment payment = invocation.getArgument(0);
              ReflectionTestUtils.setField(payment, "id", idSequence.incrementAndGet());
              storedPayment.set(payment);
              return payment;
            });
    lenient()
        .when(persistenceService.save(any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    lenient()
        .when(persistenceService.executeInTransaction(any()))
        .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
    lenient()
        .when(feeCalculationPort.calculateFee(any(), any(), any()))
        .thenReturn(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("Bill inquiry maps a biller BILL_NOT_FOUND response to BILL_NOT_FOUND")
  void shouldMapBillNotFoundErrorCode() {
    when(billerPort.inquire(any(BillerInquiryCommand.class)))
        .thenReturn(
            new BillerInquiryResult(
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-UNKNOWN",
                null,
                null,
                false,
                "BILL_NOT_FOUND",
                "Unknown meter"));

    assertThatThrownBy(
            () ->
                paymentService.inquireBill(
                    new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", "MTR-UNKNOWN", null)))
        .isInstanceOf(BillInquiryException.class)
        .satisfies(
            ex -> {
              BillInquiryException billInquiryException = (BillInquiryException) ex;
              assertThat(billInquiryException.getCode()).isEqualTo("BILL_NOT_FOUND");
              assertThat(billInquiryException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(billInquiryException.getMessage()).isEqualTo("Unknown meter");
            });
  }

  @Test
  @DisplayName("Bill inquiry preserves a biller BILLER_UNAVAILABLE error code")
  void shouldPreserveBillerUnavailableErrorCode() {
    when(billerPort.inquire(any(BillerInquiryCommand.class)))
        .thenReturn(
            new BillerInquiryResult(
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-1",
                null,
                null,
                false,
                "BILLER_UNAVAILABLE",
                "Biller did not respond in time."));

    assertThatThrownBy(
            () ->
                paymentService.inquireBill(
                    new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", "MTR-1", null)))
        .isInstanceOf(BillInquiryException.class)
        .satisfies(
            ex -> {
              BillInquiryException billInquiryException = (BillInquiryException) ex;
              assertThat(billInquiryException.getCode()).isEqualTo("BILLER_UNAVAILABLE");
              assertThat(billInquiryException.getStatus())
                  .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            });
  }

  @Test
  @DisplayName("Bill inquiry preserves a provider-specific biller error code")
  void shouldPreserveProviderSpecificInquiryErrorCode() {
    when(billerPort.inquire(any(BillerInquiryCommand.class)))
        .thenReturn(
            new BillerInquiryResult(
                "AQUACO",
                "WATER_BILL",
                "ACC-BAD",
                null,
                null,
                false,
                "INVALID_ACCOUNT",
                "Account is not recognized by AquaCo."));

    assertThatThrownBy(
            () ->
                paymentService.inquireBill(
                    new BillInquiryRequest("AQUACO", "WATER_BILL", "ACC-BAD", null)))
        .isInstanceOf(BillInquiryException.class)
        .satisfies(
            ex -> {
              BillInquiryException billInquiryException = (BillInquiryException) ex;
              assertThat(billInquiryException.getCode()).isEqualTo("INVALID_ACCOUNT");
              assertThat(billInquiryException.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            });
  }

  @Test
  @DisplayName("Synchronous biller REFUSED transitions to FAILED and releases held funds once")
  void shouldReleaseHoldOnceWhenBillerRefusesSynchronously() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-refused-sync-1",
            1,
            10,
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"));
    when(paymentRepository.findByIdempotencyKey("idem-refused-sync-1"))
        .thenReturn(Optional.empty());
    when(walletPort.holdFunds(10, 101, new BigDecimal("120.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-AQUA-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(
                BillerOutcome.REFUSED, null, "AQUA_OVERPAYMENT", "Amount exceeds bill balance"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.id()).isEqualTo(101);
    assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(response.reasonCode()).isEqualTo("BILLER_REFUSED");
    assertThat(storedPayment.get().isHoldReleased()).isTrue();
    verify(walletPort, times(1)).releaseHold(101);
    verify(walletPort, never()).captureHold(any());
  }

  @Test
  @DisplayName("Synchronous UNKNOWN biller outcome does not release the held funds")
  void shouldNotReleaseHoldWhenBillerOutcomeIsUnknown() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-unknown-sync-1",
            2,
            20,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("200.00"));
    when(paymentRepository.findByIdempotencyKey("idem-unknown-sync-1"))
        .thenReturn(Optional.empty());
    when(walletPort.holdFunds(20, 101, new BigDecimal("200.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-UNK-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.UNKNOWN, null, null, "Biller timed out"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.UNKNOWN);
    verify(walletPort, never()).releaseHold(any());
    verify(walletPort, never()).captureHold(any());
  }

  @Test
  @DisplayName("Replaying a refused payment request does not release the hold a second time")
  void shouldReleaseHoldOnlyOnceWhenRefusedPaymentIsReplayed() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-refused-replay-1",
            3,
            30,
            "AQUACO",
            "WATER_BILL",
            "ACC-88",
            new BigDecimal("150.00"));
    when(paymentRepository.findByIdempotencyKey("idem-refused-replay-1"))
        .thenAnswer(invocation -> Optional.ofNullable(storedPayment.get()));
    when(walletPort.holdFunds(30, 101, new BigDecimal("150.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-AQUA-2", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(
                BillerOutcome.REFUSED, null, "AQUA_OVERPAYMENT", "Amount exceeds bill balance"));

    PaymentResponse first = paymentService.createPayment(request);
    PaymentResponse replay = paymentService.createPayment(request);

    assertThat(first.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(replay.id()).isEqualTo(first.id());
    assertThat(replay.status()).isEqualTo(PaymentStatus.FAILED);
    verify(walletPort, times(1)).releaseHold(101);
    verify(billerPort, times(1)).submitPayment(any(BillerPaymentCommand.class));
  }

  @Test
  @DisplayName("Synchronous REFUSED marks holdReleased so a later hold release skips the wallet")
  void shouldNotReleaseHoldAgainAfterSynchronousRefusal() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-refused-guard-1",
            4,
            40,
            "AQUACO",
            "WATER_BILL",
            "ACC-99",
            new BigDecimal("130.00"));
    when(paymentRepository.findByIdempotencyKey("idem-refused-guard-1"))
        .thenReturn(Optional.empty());
    when(walletPort.holdFunds(40, 101, new BigDecimal("130.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-AQUA-3", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(
                BillerOutcome.REFUSED, null, "AQUA_OVERPAYMENT", "Amount exceeds bill balance"));
    when(paymentRepository.findById(101))
        .thenAnswer(invocation -> Optional.ofNullable(storedPayment.get()));

    PaymentResponse refused = paymentService.createPayment(request);
    PaymentResponse released = paymentService.releaseHoldForFailedPayment(101, "HOLD_RELEASED");

    assertThat(refused.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(released.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(storedPayment.get().isHoldReleased()).isTrue();
    verify(walletPort, times(1)).releaseHold(101);
    verify(dailyUsageService, never()).recordReleased(any(), any());
  }

  @Test
  @DisplayName("Repeated hold release for the same failed payment invokes wallet release once")
  void shouldNotReleaseHoldTwiceWhenReleaseHoldIsCalledRepeatedly() {
    Payment failedPayment =
        Payment.initiate(
            "PAY-FAIL-GUARD-1",
            "idem-fail-guard-1",
            "hash-fail-guard-1",
            5,
            50,
            "AQUACO",
            "WATER_BILL",
            "ACC-100",
            new BigDecimal("140.00"),
            new BigDecimal("0.00"));
    ReflectionTestUtils.setField(failedPayment, "id", 777);
    failedPayment.holdFunds("HOLD-AQUA-4", "WALLET_HOLD_CONFIRMED");
    failedPayment.sendToBiller("BILLER_DISPATCHED");
    failedPayment.fail("BILLER_REFUSED", "Amount exceeds bill balance", "E_OVER", "BILLER_REFUSED");
    when(paymentRepository.findById(777)).thenReturn(Optional.of(failedPayment));

    PaymentResponse first = paymentService.releaseHoldForFailedPayment(777, "HOLD_RELEASED");
    PaymentResponse second = paymentService.releaseHoldForFailedPayment(777, "HOLD_RELEASED");

    assertThat(first.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(second.status()).isEqualTo(PaymentStatus.REFUNDED);
    assertThat(failedPayment.isHoldReleased()).isTrue();
    verify(walletPort, times(1)).releaseHold(777);
    verify(dailyUsageService, times(1)).recordReleased(5, new BigDecimal("140.00"));
  }
}
