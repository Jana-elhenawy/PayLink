package com.paylink.payment.fraud;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.paylink.payment.exception.PaymentRejectedException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

/** TDD Red Phase: ordered Chain of Responsibility execution stops at the first rejection. */
class PaymentValidationChainTest {

  @Test
  @DisplayName("Handlers run in order and the chain stops at the first rejection")
  void shouldStopAtFirstRejection() {
    PaymentValidationHandler first = mock(PaymentValidationHandler.class);
    PaymentValidationHandler second = mock(PaymentValidationHandler.class);
    PaymentValidationChain chain = new PaymentValidationChain(List.of(first, second));
    PaymentValidationContext context =
        new PaymentValidationContext(1, 10, new BigDecimal("100.00"));

    doThrow(new PaymentRejectedException("ACCOUNT_BLOCKED", "Blocked", HttpStatus.FORBIDDEN))
        .when(first)
        .validate(context);

    assertThatThrownBy(() -> chain.validate(context))
        .isInstanceOf(PaymentRejectedException.class);

    InOrder order = inOrder(first, second);
    order.verify(first).validate(context);
    verify(second, never()).validate(context);
  }

  @Test
  @DisplayName("All handlers run when no handler rejects")
  void shouldRunAllHandlersWhenAccepted() {
    PaymentValidationHandler first = mock(PaymentValidationHandler.class);
    PaymentValidationHandler second = mock(PaymentValidationHandler.class);
    PaymentValidationChain chain = new PaymentValidationChain(List.of(first, second));
    PaymentValidationContext context =
        new PaymentValidationContext(1, 10, new BigDecimal("100.00"));

    chain.validate(context);

    InOrder order = inOrder(first, second);
    order.verify(first).validate(context);
    order.verify(second).validate(context);
  }
}
