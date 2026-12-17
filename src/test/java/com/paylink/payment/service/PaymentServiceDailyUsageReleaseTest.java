package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.fraud.PaymentValidationChain;
import com.paylink.payment.fraud.handler.DailyLimitHandler;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.port.WalletPort.HoldFundsResult;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.usage.entity.DailyUsage;
import com.paylink.payment.usage.repository.DailyUsageRepository;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Daily usage must be released when a synchronously refused biller payment is not charged. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceDailyUsageReleaseTest {

  private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  private static final Integer USER_ID = 1;
  private static final Integer WALLET_ID = 10;

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageRepository dailyUsageRepository;

  private DailyUsageService dailyUsageService;
  private PaymentService paymentService;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    Map<LocalDate, DailyUsage> usages = new HashMap<>();
    lenient()
        .when(dailyUsageRepository.findByUserIdAndUsageDate(eq(USER_ID), any(LocalDate.class)))
        .thenAnswer(invocation -> Optional.ofNullable(usages.get(invocation.getArgument(1))));
    lenient()
        .when(dailyUsageRepository.save(any(DailyUsage.class)))
        .thenAnswer(
            invocation -> {
              DailyUsage usage = invocation.getArgument(0);
              usages.put(usage.getUsageDate(), usage);
              return usage;
            });
    dailyUsageService = new DailyUsageService(dailyUsageRepository, clock);

    AccountProfilePort accountProfilePort = mock(AccountProfilePort.class);
    lenient().when(accountProfilePort.getProfile(USER_ID)).thenReturn(AccountProfile.activeBasic());
    PaymentValidationChain validationChain =
        new PaymentValidationChain(
            List.of(new DailyLimitHandler(accountProfilePort, dailyUsageService)));

    paymentService =
        new PaymentService(
            paymentRepository,
            persistenceService,
            walletPort,
            billerPort,
            new StubFeeCalculationAdapter(),
            validationChain,
            agentCommissionService,
            dailyUsageService,
            new RequestHashCalculator());

    AtomicInteger idSequence = new AtomicInteger(100);
    lenient()
        .when(persistenceService.createInitiatedPayment(any(Payment.class)))
        .thenAnswer(
            invocation -> {
              Payment payment = invocation.getArgument(0);
              ReflectionTestUtils.setField(payment, "id", idSequence.incrementAndGet());
              return payment;
            });
    lenient()
        .when(persistenceService.save(any(Payment.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    lenient()
        .when(persistenceService.executeInTransaction(any(Supplier.class)))
        .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
    lenient()
        .when(paymentRepository.findByIdempotencyKey(anyString()))
        .thenReturn(Optional.empty());
    lenient()
        .when(walletPort.holdFunds(eq(WALLET_ID), any(), any(BigDecimal.class)))
        .thenReturn(new HoldFundsResult(true, "HOLD-1", null, null));
  }

  @Test
  @DisplayName(
      "A REFUSED 5,000 EGP BASIC payment releases daily usage so a same-day 100 EGP payment"
          + " succeeds")
  void shouldReleaseDailyUsageWhenBillerRefuses() {
    when(billerPort.submitPayment(any(BillerPaymentCommand.class)))
        .thenReturn(
            new BillerPaymentResult(BillerOutcome.REFUSED, null, "E_REFUSED", "Refused"),
            new BillerPaymentResult(BillerOutcome.CONFIRMED, "TX-2", null, null));

    PaymentResponse refused = paymentService.createPayment(request("idem-refused-5000", "5000.00"));
    assertThat(refused.status()).isEqualTo(PaymentStatus.FAILED);
    assertThat(dailyUsageService.currentTotal(USER_ID)).isEqualByComparingTo("0.00");

    PaymentResponse second = paymentService.createPayment(request("idem-success-100", "100.00"));
    assertThat(second.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(dailyUsageService.currentTotal(USER_ID)).isEqualByComparingTo("100.00");
  }

  private static CreatePaymentRequest request(String idempotencyKey, String amount) {
    return new CreatePaymentRequest(
        idempotencyKey,
        USER_ID,
        WALLET_ID,
        "ELECTROCO",
        "ELECTRICITY_BILL",
        "MTR-1",
        new BigDecimal(amount));
  }
}
