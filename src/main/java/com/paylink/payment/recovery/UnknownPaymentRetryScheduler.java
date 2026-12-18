package com.paylink.payment.recovery;

import com.paylink.payment.model.Payment;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled scanner that re-checks due {@code UNKNOWN} payments using the 1/5/15 minute backoff.
 *
 * <p>Each payment is processed in its own transaction by {@link UnknownPaymentRecoveryService}; a
 * failure for one payment is logged and never aborts the rest of the batch.
 */
@Component
public class UnknownPaymentRetryScheduler {

  private static final Logger log = LoggerFactory.getLogger(UnknownPaymentRetryScheduler.class);

  private final PaymentRepository paymentRepository;
  private final UnknownPaymentRecoveryService recoveryService;
  private final Clock clock;

  public UnknownPaymentRetryScheduler(
      PaymentRepository paymentRepository,
      UnknownPaymentRecoveryService recoveryService,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.recoveryService = recoveryService;
    this.clock = clock;
  }

  @Scheduled(
      fixedDelayString = "${paylink.recovery.retry-interval-ms:60000}",
      initialDelayString = "${paylink.recovery.initial-delay-ms:60000}")
  public void runScheduledRecovery() {
    int processed = retryDueUnknownPayments();
    if (processed > 0) {
      log.info("Processed {} UNKNOWN payment recovery checks", processed);
    }
  }

  /** Processes every due {@code UNKNOWN} payment and returns the number successfully handled. */
  public int retryDueUnknownPayments() {
    Instant now = Instant.now(clock);
    List<Payment> due = paymentRepository.findRecoverablePayments(PaymentStatus.UNKNOWN, now);
    int processed = 0;
    for (Payment payment : due) {
      try {
        recoveryService.recoverPayment(payment.getId());
        processed++;
      } catch (RuntimeException ex) {
        log.warn("Unknown-payment recovery failed for payment {}", payment.getId(), ex);
      }
    }
    return processed;
  }
}
