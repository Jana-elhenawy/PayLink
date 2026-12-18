package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentLifecycleEventPublisher;
import com.paylink.payment.fraud.PaymentValidationChain;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.BillerPort;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: Part 1 flows publish domain events for terminal payment outcomes. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceDomainEventsTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private PaymentValidationChain validationChain;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageService dailyUsageService;
  @Mock private ApplicationEventPublisher eventPublisher;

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
            new RequestHashCalculator(),
            new PaymentLifecycleEventPublisher(eventPublisher));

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
  @DisplayName("A biller-confirmed payment publishes PaymentCompletedEvent after completion")
  void shouldPublishCompletedEventWhenBillerConfirms() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-event-completed-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"));
    when(paymentRepository.findByIdempotencyKey("idem-event-completed-1"))
        .thenReturn(Optional.empty());
    when(walletPort.holdFunds(eq(10), eq(101), eq(new BigDecimal("100.00"))))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-1", null, null));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.COMPLETED);
    verify(eventPublisher).publishEvent(any(PaymentCompletedEvent.class));
  }

  @Test
  @DisplayName("A biller-refused payment publishes PaymentFailedEvent after the FAILED transition")
  void shouldPublishFailedEventWhenBillerRefuses() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-event-failed-1",
            1,
            10,
            "AQUACO",
            "WATER_BILL",
            "ACC-77",
            new BigDecimal("120.00"));
    when(paymentRepository.findByIdempotencyKey("idem-event-failed-1"))
        .thenReturn(Optional.empty());
    when(walletPort.holdFunds(eq(10), eq(101), eq(new BigDecimal("120.00"))))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.REFUSED, null, "E_REFUSED", "Refused"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
    verify(eventPublisher).publishEvent(any(PaymentFailedEvent.class));
  }
}
