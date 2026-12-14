package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.exception.PaymentRejectedException;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: financial controls are wired into the Part 1 payment orchestration. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceFinancialControlsTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private FeeCalculationPort feeCalculationPort;
  @Mock private PaymentValidationChain validationChain;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageService dailyUsageService;

  private PaymentService paymentService;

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
  @DisplayName("Bill inquiry uses the real FeeCalculationPort implementation")
  void shouldUseFeePortForInquiry() {
    when(billerPort.inquire(any(BillerInquiryCommand.class)))
        .thenReturn(
            new BillerInquiryResult(
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-1",
                new BigDecimal("350.00"),
                "INQ-1",
                true,
                null,
                null));
    when(feeCalculationPort.calculateFee(
            "ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00")))
        .thenReturn(new BigDecimal("2.50"));

    BillInquiryResponse response =
        paymentService.inquireBill(
            new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", "MTR-1", null));

    assertThat(response.fee()).isEqualByComparingTo("2.50");
    assertThat(response.totalAmount()).isEqualByComparingTo("352.50");
    verify(feeCalculationPort)
        .calculateFee("ELECTROCO", "ELECTRICITY_BILL", new BigDecimal("350.00"));
  }

  @Test
  @DisplayName("Payment creation applies the calculated fee to the total amount")
  void shouldApplyCalculatedFeeToPayment() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-fee-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"));
    when(paymentRepository.findByIdempotencyKey("idem-fee-1")).thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("2.50"));
    when(walletPort.holdFunds(eq(10), eq(101), eq(new BigDecimal("102.50"))))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-1", null, null));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.fee()).isEqualByComparingTo("2.50");
    assertThat(response.totalAmount()).isEqualByComparingTo("102.50");
    verify(walletPort).holdFunds(10, 101, new BigDecimal("102.50"));
  }

  @Test
  @DisplayName("Validation runs before WalletPort.holdFunds and BillerPort submission")
  void shouldValidateBeforeHoldingFunds() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-order-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"));
    when(paymentRepository.findByIdempotencyKey("idem-order-1")).thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("0.00"));
    when(walletPort.holdFunds(10, 101, new BigDecimal("100.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-1", null, null));

    paymentService.createPayment(request);

    InOrder order = inOrder(validationChain, walletPort, billerPort);
    order.verify(validationChain).validate(any());
    order.verify(walletPort).holdFunds(10, 101, new BigDecimal("100.00"));
    order.verify(billerPort).submitPayment(any(BillerPaymentCommand.class));
  }

  @Test
  @DisplayName("A rejected validation transitions to REJECTED without holding funds or calling biller")
  void shouldRejectPaymentWhenValidationFails() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-reject-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("4.99"));
    when(paymentRepository.findByIdempotencyKey("idem-reject-1")).thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("0.00"));
    doThrow(
            new PaymentRejectedException(
                "PAYMENT_AMOUNT_TOO_LOW", "Amount is below 5.00 EGP", HttpStatus.BAD_REQUEST))
        .when(validationChain)
        .validate(any());

    assertThatThrownBy(() -> paymentService.createPayment(request))
        .isInstanceOf(PaymentRejectedException.class);

    verify(walletPort, never()).holdFunds(any(), any(), any());
    verifyNoInteractions(billerPort);

    ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
    verify(persistenceService).save(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(PaymentStatus.REJECTED);
    assertThat(captor.getValue().getReasonCode()).isEqualTo("PAYMENT_AMOUNT_TOO_LOW");
  }

  @Test
  @DisplayName("Completed agent payment requests a 40% commission credit")
  void shouldCreditCommissionWhenAgentPaymentCompletes() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-agent-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"),
            7,
            70);
    when(paymentRepository.findByIdempotencyKey("idem-agent-1")).thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("2.50"));
    when(walletPort.holdFunds(10, 101, new BigDecimal("102.50")))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-1", null, null));

    paymentService.createPayment(request);

    ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
    verify(agentCommissionService).creditOnCompletion(captor.capture());
    assertThat(captor.getValue().getId()).isEqualTo(101);
    assertThat(captor.getValue().getAgentId()).isEqualTo(7);
    assertThat(captor.getValue().getAgentWalletId()).isEqualTo(70);
  }

  @Test
  @DisplayName("A refused biller payment never requests an agent commission")
  void shouldNotCreditCommissionWhenBillerRefuses() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-agent-refused-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"),
            7,
            70);
    when(paymentRepository.findByIdempotencyKey("idem-agent-refused-1"))
        .thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("2.50"));
    when(walletPort.holdFunds(10, 101, new BigDecimal("102.50")))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.REFUSED, null, "E1", "Refused"));

    paymentService.createPayment(request);

    verify(agentCommissionService, never()).creditOnCompletion(any());
  }

  @Test
  @DisplayName("Successful hold records today's daily usage before biller dispatch")
  void shouldRecordDailyUsageWhenFundsAreHeld() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-usage-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"));
    when(paymentRepository.findByIdempotencyKey("idem-usage-1")).thenReturn(Optional.empty());
    when(feeCalculationPort.calculateFee(any(), any(), any())).thenReturn(new BigDecimal("0.00"));
    when(walletPort.holdFunds(10, 101, new BigDecimal("100.00")))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-1", null, null));

    paymentService.createPayment(request);

    verify(dailyUsageService).recordHeld(1, new BigDecimal("100.00"));
  }
}
