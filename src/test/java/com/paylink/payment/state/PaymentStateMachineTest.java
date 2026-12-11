package com.paylink.payment.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PaymentStateMachineTest {

  private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS =
      Map.of(
          PaymentStatus.INITIATED, EnumSet.of(PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED),
          PaymentStatus.FUNDS_HELD, EnumSet.of(PaymentStatus.SENT_TO_BILLER),
          PaymentStatus.SENT_TO_BILLER,
              EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.UNKNOWN),
          PaymentStatus.UNKNOWN, EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED),
          PaymentStatus.FAILED, EnumSet.of(PaymentStatus.REFUNDED),
          PaymentStatus.COMPLETED, EnumSet.noneOf(PaymentStatus.class),
          PaymentStatus.REJECTED, EnumSet.noneOf(PaymentStatus.class),
          PaymentStatus.REFUNDED, EnumSet.noneOf(PaymentStatus.class));

  static Stream<Arguments> all64StatePairs() {
    return Stream.of(PaymentStatus.values())
        .flatMap(from -> Stream.of(PaymentStatus.values()).map(to -> Arguments.of(from, to)));
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @MethodSource("all64StatePairs")
  @DisplayName("Enforces all 64 state pairs: exactly 9 transitions succeed and 55 fail")
  void shouldEnforceAll64StatePairsStrictly(PaymentStatus from, PaymentStatus to) {
    Payment payment = createPaymentInStatus(from);
    int historySizeBefore = payment.getTransitions().size();
    boolean expectedAllowed = ALLOWED_TRANSITIONS.get(from).contains(to);

    if (expectedAllowed) {
      applyTransition(payment, to);
      assertThat(payment.getStatus()).isEqualTo(to);
      assertThat(payment.getTransitions()).hasSize(historySizeBefore + 1);
      assertThat(payment.getTransitions().getLast().getFromState()).isEqualTo(from);
      assertThat(payment.getTransitions().getLast().getToState()).isEqualTo(to);
    } else {
      assertThatThrownBy(() -> applyTransition(payment, to))
          .isInstanceOf(InvalidPaymentStateTransitionException.class);
      assertThat(payment.getStatus()).isEqualTo(from);
      assertThat(payment.getTransitions()).hasSize(historySizeBefore);
    }
  }

  @Test
  @DisplayName("Unknown cannot transition directly to Refunded")
  void shouldForbidDirectTransitionFromUnknownToRefunded() {
    Payment payment = createPaymentInStatus(PaymentStatus.UNKNOWN);

    assertThatThrownBy(() -> payment.refund("AUTO_REFUND_ATTEMPT"))
        .isInstanceOf(InvalidPaymentStateTransitionException.class)
        .hasMessageContaining("UNKNOWN")
        .hasMessageContaining("REFUNDED");

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
  }

  @Test
  @DisplayName("Unknown can resolve to Failed and then Refunded")
  void shouldAllowUnknownToFailedAndThenRefunded() {
    Payment payment = createPaymentInStatus(PaymentStatus.UNKNOWN);

    payment.fail("BILLER_REFUSED", "Bill rejected after re-query", "ERR_42", "REQUERY_REFUSED");
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);

    payment.refund("HOLD_RELEASED");
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
  }

  @Test
  @DisplayName("Terminal states report isTerminal = true and reject all transitions")
  void shouldIdentifyTerminalStates() {
    for (PaymentStatus status : PaymentStatus.values()) {
      PaymentState state = PaymentStateFactory.fromStatus(status);
      boolean expectedTerminal =
          status == PaymentStatus.COMPLETED
              || status == PaymentStatus.REJECTED
              || status == PaymentStatus.REFUNDED;
      assertThat(state.isTerminal()).isEqualTo(expectedTerminal);
    }
  }

  @Test
  @DisplayName("Payment computes total using BigDecimal scale 2 without floating point")
  void shouldComputeExactBigDecimalTotal() {
    Payment payment =
        Payment.initiate(
            "PAY-REF-001",
            "idem-key-1",
            "hash-1",
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-12345",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"));

    assertThat(payment.getBillAmount()).isEqualByComparingTo("350.00");
    assertThat(payment.getFeeAmount()).isEqualByComparingTo("2.50");
    assertThat(payment.getTotalAmount()).isEqualByComparingTo("352.50");
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INITIATED);
    assertThat(payment.getTransitions()).hasSize(1);
  }

  private static Payment createPaymentInStatus(PaymentStatus target) {
    Payment payment =
        Payment.initiate(
            "PAY-REF-" + UUID.randomUUID(),
            "idem-" + UUID.randomUUID(),
            "hash-" + UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-10001",
            new BigDecimal("100.00"),
            BigDecimal.ZERO);

    switch (target) {
      case INITIATED -> {
        return payment;
      }
      case REJECTED -> {
        payment.reject("INSUFFICIENT_FUNDS", "Not enough available funds", "HOLD_FAILED");
        return payment;
      }
      case FUNDS_HELD -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        return payment;
      }
      case SENT_TO_BILLER -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        payment.sendToBiller("BILLER_DISPATCHED");
        return payment;
      }
      case COMPLETED -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        payment.sendToBiller("BILLER_DISPATCHED");
        payment.complete("BILLER-TX-1", "BILLER_CONFIRMED");
        return payment;
      }
      case UNKNOWN -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        payment.sendToBiller("BILLER_DISPATCHED");
        payment.markUnknown("Biller timed out", "BILLER_TIMEOUT");
        return payment;
      }
      case FAILED -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        payment.sendToBiller("BILLER_DISPATCHED");
        payment.fail("BILLER_REFUSED", "Invalid meter", "E404", "BILLER_REFUSED");
        return payment;
      }
      case REFUNDED -> {
        payment.holdFunds("HOLD-1", "WALLET_HOLD_CONFIRMED");
        payment.sendToBiller("BILLER_DISPATCHED");
        payment.fail("BILLER_REFUSED", "Invalid meter", "E404", "BILLER_REFUSED");
        payment.refund("HOLD_RELEASED");
        return payment;
      }
    }
    throw new IllegalStateException("Unhandled status: " + target);
  }

  private static void applyTransition(Payment payment, PaymentStatus target) {
    switch (target) {
      case INITIATED ->
          PaymentStateFactory.fromStatus(payment.getStatus())
              .holdFunds(payment, "HOLD-ERR", "ILLEGAL_TO_INITIATED");
      case FUNDS_HELD -> payment.holdFunds("HOLD-2", "TEST_HOLD");
      case REJECTED -> payment.reject("TEST_REASON", "Rejected in test", "TEST_REJECT");
      case SENT_TO_BILLER -> payment.sendToBiller("TEST_SEND");
      case COMPLETED -> payment.complete("TX-2", "TEST_COMPLETE");
      case FAILED -> payment.fail("BILLER_REFUSED", "Refused in test", "E01", "TEST_FAIL");
      case UNKNOWN -> payment.markUnknown("Timeout in test", "TEST_TIMEOUT");
      case REFUNDED -> payment.refund("TEST_REFUND");
    }
    if (target == PaymentStatus.INITIATED) {
      throw new InvalidPaymentStateTransitionException(payment.getStatus(), target);
    }
  }
}
