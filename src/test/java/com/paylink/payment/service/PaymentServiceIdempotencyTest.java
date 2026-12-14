package com.paylink.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.exception.IdempotencyKeyRequiredException;
import com.paylink.payment.exception.IdempotencyKeyReusedException;
import com.paylink.payment.fraud.PaymentValidationChain;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.FeeCalculationPort;
import com.paylink.payment.port.WalletPort;
import com.paylink.payment.repository.PaymentRepository;
import com.paylink.payment.usage.service.DailyUsageService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class PaymentServiceIdempotencyTest {

  @Mock private PaymentRepository paymentRepository;
  @Mock private PaymentPersistenceService persistenceService;
  @Mock private WalletPort walletPort;
  @Mock private BillerPort billerPort;
  @Mock private FeeCalculationPort feeCalculationPort;
  @Mock private PaymentValidationChain validationChain;
  @Mock private AgentCommissionService agentCommissionService;
  @Mock private DailyUsageService dailyUsageService;

  private RequestHashCalculator requestHashCalculator;
  private PaymentService paymentService;

  @BeforeEach
  void setUp() {
    requestHashCalculator = new RequestHashCalculator();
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
            requestHashCalculator);
    lenient()
        .when(feeCalculationPort.calculateFee(any(), any(), any()))
        .thenReturn(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName("Same idempotency key and same payload returns original payment without re-charging")
  void shouldReturnOriginalPaymentWhenSameKeyAndSamePayload() {
    Integer userId = 1;
    Integer walletId = 10;
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-key-100",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-555",
            new BigDecimal("350.00"));
    String hash = requestHashCalculator.hash(request);

    Payment existing =
        Payment.initiate(
            "PAY-ORIG-100",
            "idem-key-100",
            hash,
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-555",
            new BigDecimal("350.00"),
            new BigDecimal("0.00"));
    existing.holdFunds("HOLD-100", "WALLET_HOLD_CONFIRMED");
    existing.sendToBiller("BILLER_DISPATCHED");
    existing.complete("BILLER-TX-100", "BILLER_CONFIRMED");

    when(paymentRepository.findByIdempotencyKey("idem-key-100")).thenReturn(Optional.of(existing));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.reference()).isEqualTo("PAY-ORIG-100");
    assertThat(response.status()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(response.billAmount()).isEqualByComparingTo("350.00");
    verifyNoInteractions(walletPort, billerPort);
    verify(persistenceService, never()).createInitiatedPayment(any());
  }

  @Test
  @DisplayName(
      "Same idempotency key with equivalent BigDecimal scale (100.0 vs 100.00) replays safely")
  void shouldTreatEquivalentBigDecimalScaleAsSamePayload() {
    Integer userId = 2;
    Integer walletId = 20;
    CreatePaymentRequest first =
        new CreatePaymentRequest(
            "idem-scale-1",
            userId,
            walletId,
            "AQUACO",
            "WATER_BILL",
            "ACC-1",
            new BigDecimal("100.00"));
    CreatePaymentRequest replay =
        new CreatePaymentRequest(
            "idem-scale-1",
            userId,
            walletId,
            "AQUACO",
            "WATER_BILL",
            "ACC-1",
            new BigDecimal("100.0"));

    Payment existing =
        Payment.initiate(
            "PAY-SCALE-1",
            "idem-scale-1",
            requestHashCalculator.hash(first),
            userId,
            walletId,
            "AQUACO",
            "WATER_BILL",
            "ACC-1",
            new BigDecimal("100.00"),
            new BigDecimal("0.00"));
    existing.holdFunds("HOLD-S1", "WALLET_HOLD_CONFIRMED");
    existing.sendToBiller("BILLER_DISPATCHED");

    when(paymentRepository.findByIdempotencyKey("idem-scale-1")).thenReturn(Optional.of(existing));

    PaymentResponse response = paymentService.createPayment(replay);

    assertThat(response.reference()).isEqualTo("PAY-SCALE-1");
    assertThat(response.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
    verifyNoInteractions(walletPort, billerPort);
  }

  @Test
  @DisplayName("Same idempotency key with different payload throws IdempotencyKeyReusedException")
  void shouldRejectWhenSameKeyAndDifferentPayload() {
    Integer userId = 3;
    Integer walletId = 30;
    CreatePaymentRequest original =
        new CreatePaymentRequest(
            "idem-key-200",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-555",
            new BigDecimal("350.00"));
    CreatePaymentRequest differentAmount =
        new CreatePaymentRequest(
            "idem-key-200",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-555",
            new BigDecimal("450.00"));

    Payment existing =
        Payment.initiate(
            "PAY-ORIG-200",
            "idem-key-200",
            requestHashCalculator.hash(original),
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-555",
            new BigDecimal("350.00"),
            new BigDecimal("0.00"));

    when(paymentRepository.findByIdempotencyKey("idem-key-200")).thenReturn(Optional.of(existing));

    assertThatThrownBy(() -> paymentService.createPayment(differentAmount))
        .isInstanceOf(IdempotencyKeyReusedException.class);

    verifyNoInteractions(walletPort, billerPort);
    verify(persistenceService, never()).createInitiatedPayment(any());
  }

  @Test
  @DisplayName("Blank or missing idempotency key is rejected")
  void shouldRejectMissingIdempotencyKey() {
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "   ", 4, 40, "ELECTROCO", "ELECTRICITY_BILL", "MTR-555", new BigDecimal("100.00"));

    assertThatThrownBy(() -> paymentService.createPayment(request))
        .isInstanceOf(IdempotencyKeyRequiredException.class);

    verifyNoInteractions(walletPort, billerPort, paymentRepository);
  }

  @Test
  @DisplayName("Concurrent duplicate insert collision returns winning payment when payload matches")
  void shouldHandleConcurrentDuplicateInsertWithMatchingPayload() {
    Integer userId = 5;
    Integer walletId = 50;
    CreatePaymentRequest request =
        new CreatePaymentRequest(
            "idem-race-1",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-777",
            new BigDecimal("250.00"));
    String hash = requestHashCalculator.hash(request);

    Payment winner =
        Payment.initiate(
            "PAY-WINNER-1",
            "idem-race-1",
            hash,
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-777",
            new BigDecimal("250.00"),
            new BigDecimal("0.00"));
    winner.holdFunds("HOLD-W1", "WALLET_HOLD_CONFIRMED");
    winner.sendToBiller("BILLER_DISPATCHED");

    when(paymentRepository.findByIdempotencyKey("idem-race-1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(winner));
    when(persistenceService.createInitiatedPayment(any()))
        .thenThrow(new DataIntegrityViolationException("Duplicate idempotency_key"));

    PaymentResponse response = paymentService.createPayment(request);

    assertThat(response.reference()).isEqualTo("PAY-WINNER-1");
    assertThat(response.status()).isEqualTo(PaymentStatus.SENT_TO_BILLER);
    verifyNoInteractions(walletPort, billerPort);
  }

  @Test
  @DisplayName("Concurrent duplicate insert collision rejects when payload differs from winner")
  void shouldRejectConcurrentDuplicateInsertWhenPayloadDiffers() {
    Integer userId = 6;
    Integer walletId = 60;
    CreatePaymentRequest winnerRequest =
        new CreatePaymentRequest(
            "idem-race-2",
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-777",
            new BigDecimal("250.00"));
    CreatePaymentRequest losingRequest =
        new CreatePaymentRequest(
            "idem-race-2",
            userId,
            walletId,
            "TOPUPNET",
            "MOBILE_TOPUP",
            "01000000000",
            new BigDecimal("50.00"));

    Payment winner =
        Payment.initiate(
            "PAY-WINNER-2",
            "idem-race-2",
            requestHashCalculator.hash(winnerRequest),
            userId,
            walletId,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-777",
            new BigDecimal("250.00"),
            new BigDecimal("0.00"));

    when(paymentRepository.findByIdempotencyKey("idem-race-2"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(winner));
    when(persistenceService.createInitiatedPayment(any()))
        .thenThrow(new DataIntegrityViolationException("Duplicate idempotency_key"));

    assertThatThrownBy(() -> paymentService.createPayment(losingRequest))
        .isInstanceOf(IdempotencyKeyReusedException.class);

    verifyNoInteractions(walletPort, billerPort);
  }
}
