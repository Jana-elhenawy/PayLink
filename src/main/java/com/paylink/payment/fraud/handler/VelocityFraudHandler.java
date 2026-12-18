package com.paylink.payment.fraud.handler;

import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.fraud.PaymentValidationContext;
import com.paylink.payment.fraud.PaymentValidationHandler;
import com.paylink.payment.fraud.entity.VelocityBlock;
import com.paylink.payment.fraud.repository.VelocityBlockRepository;
import com.paylink.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Rejects more than five payment attempts in a rolling 60-second window and applies a 10-minute
 * temporary block.
 */
@Component
@Order(40)
public class VelocityFraudHandler implements PaymentValidationHandler {

  static final int MAX_ATTEMPTS = 5;
  static final Duration WINDOW = Duration.ofSeconds(60);
  static final Duration BLOCK_DURATION = Duration.ofMinutes(10);

  private final PaymentRepository paymentRepository;
  private final VelocityBlockRepository velocityBlockRepository;
  private final Clock clock;

  public VelocityFraudHandler(
      PaymentRepository paymentRepository,
      VelocityBlockRepository velocityBlockRepository,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.velocityBlockRepository = velocityBlockRepository;
    this.clock = clock;
  }

  @Override
  public void validate(PaymentValidationContext context) {
    Instant now = clock.instant();
    long attempts =
        paymentRepository.countByUserIdAndCreatedAtAfter(context.userId(), now.minus(WINDOW));

    if (attempts > MAX_ATTEMPTS) {
      velocityBlockRepository.save(
          VelocityBlock.create(
              context.userId(), now.plus(BLOCK_DURATION), "VELOCITY_LIMIT_EXCEEDED", now));
      throw new PaymentRejectedException(
          "VELOCITY_LIMIT_EXCEEDED",
          "Too many payment attempts. Payments are temporarily blocked for 10 minutes.",
          HttpStatus.TOO_MANY_REQUESTS);
    }
  }
}
