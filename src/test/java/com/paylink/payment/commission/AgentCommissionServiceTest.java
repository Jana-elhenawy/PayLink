package com.paylink.payment.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.payment.commission.entity.AgentCommission;
import com.paylink.payment.commission.repository.AgentCommissionRepository;
import com.paylink.payment.commission.service.AgentCommissionService;
import com.paylink.payment.model.Payment;
import com.paylink.payment.port.WalletPort;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** TDD Red Phase: 40% agent commission is credited only for completed agent payments. */
class AgentCommissionServiceTest {

  private static final Integer PAYMENT_ID = 501;
  private static final Integer AGENT_ID = 7;
  private static final Integer AGENT_WALLET_ID = 70;

  private final AgentCommissionRepository repository = mock(AgentCommissionRepository.class);
  private final WalletPort walletPort = mock(WalletPort.class);
  private AgentCommissionService service;

  @BeforeEach
  void setUp() {
    service = new AgentCommissionService(repository, walletPort);
    lenient().when(repository.existsByPaymentId(any())).thenReturn(false);
    lenient().when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Completed agent payment credits 40% of the service fee")
  void shouldCreditFortyPercentOfServiceFee() {
    Payment payment = completedPayment(new BigDecimal("2.50"), AGENT_ID, AGENT_WALLET_ID);

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isPresent();
    ArgumentCaptor<AgentCommission> captor = ArgumentCaptor.forClass(AgentCommission.class);
    verify(repository).save(captor.capture());
    assertThat(captor.getValue().getPaymentId()).isEqualTo(PAYMENT_ID);
    assertThat(captor.getValue().getAgentId()).isEqualTo(AGENT_ID);
    assertThat(captor.getValue().getAgentWalletId()).isEqualTo(AGENT_WALLET_ID);
    assertThat(captor.getValue().getServiceFeeAmount()).isEqualByComparingTo("2.50");
    assertThat(captor.getValue().getCommissionAmount()).isEqualByComparingTo("1.00");
    verify(walletPort)
        .creditAgentCommission(AGENT_WALLET_ID, PAYMENT_ID, new BigDecimal("1.00"));
  }

  @Test
  @DisplayName("Commission rounds HALF_UP to two decimal places")
  void shouldRoundCommissionHalfUp() {
    Payment payment = completedPayment(new BigDecimal("1.85"), AGENT_ID, AGENT_WALLET_ID);

    service.creditOnCompletion(payment);

    ArgumentCaptor<AgentCommission> captor = ArgumentCaptor.forClass(AgentCommission.class);
    verify(repository).save(captor.capture());
    assertThat(captor.getValue().getCommissionAmount()).isEqualByComparingTo("0.74");
    verify(walletPort)
        .creditAgentCommission(AGENT_WALLET_ID, PAYMENT_ID, new BigDecimal("0.74"));
  }

  @Test
  @DisplayName("Promotional zero fee produces no commission record or wallet credit")
  void shouldNotCreditCommissionWhenFeeIsZero() {
    Payment payment = completedPayment(new BigDecimal("0.00"), AGENT_ID, AGENT_WALLET_ID);

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  @Test
  @DisplayName("Non-agent payment produces no commission")
  void shouldNotCreditCommissionForNonAgentPayment() {
    Payment payment = completedPayment(new BigDecimal("2.50"), null, null);

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  @Test
  @DisplayName("Failed payment produces no commission")
  void shouldNotCreditCommissionForFailedPayment() {
    Payment payment = payment(new BigDecimal("2.50"), AGENT_ID, AGENT_WALLET_ID);
    payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.fail("BILLER_REFUSED", "Refused", "E_REFUSED", "BILLER_REFUSED");

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  @Test
  @DisplayName("Unknown payment outcome produces no commission")
  void shouldNotCreditCommissionForUnknownPayment() {
    Payment payment = payment(new BigDecimal("2.50"), AGENT_ID, AGENT_WALLET_ID);
    payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.markUnknown("Timeout", "BILLER_OUTCOME_UNKNOWN");

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  @Test
  @DisplayName("Pending SentToBiller payment produces no commission")
  void shouldNotCreditCommissionForSentToBillerPayment() {
    Payment payment = payment(new BigDecimal("2.50"), AGENT_ID, AGENT_WALLET_ID);
    payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  @Test
  @DisplayName("An existing commission for the payment is not credited twice")
  void shouldNotDoubleCreditCommission() {
    Payment payment = completedPayment(new BigDecimal("2.50"), AGENT_ID, AGENT_WALLET_ID);
    when(repository.existsByPaymentId(PAYMENT_ID)).thenReturn(true);

    Optional<AgentCommission> commission = service.creditOnCompletion(payment);

    assertThat(commission).isEmpty();
    verify(repository, never()).save(any());
    verify(walletPort, never()).creditAgentCommission(any(), any(), any());
  }

  private Payment completedPayment(BigDecimal fee, Integer agentId, Integer agentWalletId) {
    Payment payment = payment(fee, agentId, agentWalletId);
    payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
    payment.sendToBiller("BILLER_DISPATCHED");
    payment.complete("BILLER-TX-1", "BILLER_CONFIRMED");
    return payment;
  }

  private Payment payment(BigDecimal fee, Integer agentId, Integer agentWalletId) {
    Payment payment =
        Payment.initiate(
            "PAY-COMM-1",
            "idem-comm-1",
            "hash-comm-1",
            1,
            10,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-1",
            new BigDecimal("100.00"),
            fee,
            agentId,
            agentWalletId);
    ReflectionTestUtils.setField(payment, "id", PAYMENT_ID);
    return payment;
  }
}
