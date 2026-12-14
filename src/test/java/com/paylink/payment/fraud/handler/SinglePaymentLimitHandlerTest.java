package com.paylink.payment.fraud.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** TDD Red Phase: minimum and maximum single-payment amount boundaries. */
class SinglePaymentLimitHandlerTest {

  private final SinglePaymentLimitHandler handler = new SinglePaymentLimitHandler();

  @Test
  @DisplayName("An amount below 5.00 EGP is rejected with 400 PAYMENT_AMOUNT_TOO_LOW")
  void shouldRejectAmountBelowMinimum() {
    assertThatThrownBy(() -> handler.validate(context("4.99")))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("PAYMENT_AMOUNT_TOO_LOW");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            });
  }

  @Test
  @DisplayName("The minimum boundary of 5.00 EGP is accepted")
  void shouldAcceptMinimumBoundary() {
    assertThatCode(() -> handler.validate(context("5.00"))).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("The maximum boundary of 10,000.00 EGP is accepted")
  void shouldAcceptMaximumBoundary() {
    assertThatCode(() -> handler.validate(context("10000.00"))).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("An amount above 10,000.00 EGP is rejected with 400 PAYMENT_AMOUNT_TOO_HIGH")
  void shouldRejectAmountAboveMaximum() {
    assertThatThrownBy(() -> handler.validate(context("10000.01")))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("PAYMENT_AMOUNT_TOO_HIGH");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            });
  }

  private PaymentValidationContext context(String amount) {
    return new PaymentValidationContext(1, 10, new BigDecimal(amount));
  }
}
