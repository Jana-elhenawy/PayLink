package com.paylink.payment.event;

import com.paylink.payment.model.Payment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publishes payment lifecycle domain events after the corresponding state transition is persisted.
 *
 * <p>The {@link #noOp()} instance keeps constructors that predate Part 3 source-compatible.
 */
@Component
public class PaymentLifecycleEventPublisher {

  private final ApplicationEventPublisher publisher;

  public PaymentLifecycleEventPublisher(ApplicationEventPublisher publisher) {
    this.publisher = Objects.requireNonNull(publisher, "publisher must not be null");
  }

  /** Event publisher that discards every event; used by legacy constructor overloads and tests. */
  public static PaymentLifecycleEventPublisher noOp() {
    return new PaymentLifecycleEventPublisher(event -> {});
  }

  public void publishCompleted(Payment payment) {
    if (payment == null) {
      return;
    }
    publisher.publishEvent(
        new PaymentCompletedEvent(
            payment.getId(),
            payment.getReference(),
            payment.getBillerCode(),
            payment.getTotalAmount(),
            Instant.now()));
  }

  public void publishFailed(Payment payment) {
    if (payment == null) {
      return;
    }
    publisher.publishEvent(
        new PaymentFailedEvent(
            payment.getId(),
            payment.getReference(),
            payment.getReasonCode(),
            payment.getReasonMessage(),
            Instant.now()));
  }

  public void publishRefunded(Payment payment, BigDecimal refundedAmount, String reason) {
    if (payment == null) {
      return;
    }
    publisher.publishEvent(
        new PaymentRefundedEvent(
            payment.getId(), payment.getReference(), refundedAmount, reason, Instant.now()));
  }
}
