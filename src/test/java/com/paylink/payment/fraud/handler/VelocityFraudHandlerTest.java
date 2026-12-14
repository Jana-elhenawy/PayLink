package com.paylink.payment.fraud.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.entity.VelocityBlock;
import com.paylink.payment.fraud.repository.VelocityBlockRepository;
import com.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

/** TDD Red Phase: more than five attempts in 60 seconds triggers a 10-minute block. */
class VelocityFraudHandlerTest {

  private static final Instant NOW = Instant.parse("2026-05-01T10:00:00Z");
  private static final Integer USER_ID = 1;

  private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
  private final VelocityBlockRepository velocityBlockRepository =
      mock(VelocityBlockRepository.class);
  private VelocityFraudHandler handler;

  @BeforeEach
  void setUp() {
    handler =
        new VelocityFraudHandler(
            paymentRepository,
            velocityBlockRepository,
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  @DisplayName("Five attempts in the rolling 60-second window are allowed")
  void shouldAllowFiveAttempts() {
    when(paymentRepository.countByUserIdAndCreatedAtAfter(USER_ID, NOW.minusSeconds(60)))
        .thenReturn(5L);

    assertThatCode(() -> handler.validate(context())).doesNotThrowAnyException();
    verify(velocityBlockRepository, never()).save(any());
  }

  @Test
  @DisplayName("Six attempts in 60 seconds are rejected with 429 and create a 10-minute block")
  void shouldRejectMoreThanFiveAttemptsAndBlockForTenMinutes() {
    when(paymentRepository.countByUserIdAndCreatedAtAfter(USER_ID, NOW.minusSeconds(60)))
        .thenReturn(6L);

    assertThatThrownBy(() -> handler.validate(context()))
        .isInstanceOfSatisfying(
            PaymentRejectedException.class,
            ex -> {
              assertThat(ex.getCode()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
              assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            });

    ArgumentCaptor<VelocityBlock> captor = ArgumentCaptor.forClass(VelocityBlock.class);
    verify(velocityBlockRepository).save(captor.capture());
    assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
    assertThat(captor.getValue().getBlockedUntil()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    assertThat(captor.getValue().getReasonCode()).isEqualTo("VELOCITY_LIMIT_EXCEEDED");
  }

  private PaymentValidationContext context() {
    return new PaymentValidationContext(USER_ID, 10, new BigDecimal("100.00"));
  }
}
