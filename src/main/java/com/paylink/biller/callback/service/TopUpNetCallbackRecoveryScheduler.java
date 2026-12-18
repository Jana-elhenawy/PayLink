package com.paylink.biller.callback.service;

import com.paylink.biller.callback.entity.CallbackEventEntity;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.CallbackProcessingStatus;
import com.paylink.payment.port.PaymentCallbackEvent;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-dispatches durable callbacks that were not completed after their original commit.
 *
 * <p>Payment processing is idempotent under its payment row lock, so overlapping pollers or
 * provider retries cannot repeat a completed financial transition.
 */
@Component
@Profile("billers")
public class TopUpNetCallbackRecoveryScheduler {

  private static final Logger log =
      LoggerFactory.getLogger(TopUpNetCallbackRecoveryScheduler.class);

  private final CallbackEventRepository repository;
  private final ApplicationEventPublisher eventPublisher;

  public TopUpNetCallbackRecoveryScheduler(
      CallbackEventRepository repository, ApplicationEventPublisher eventPublisher) {
    this.repository = repository;
    this.eventPublisher = eventPublisher;
  }

  @Scheduled(fixedDelayString = "${paylink.billers.callback-recovery-interval-ms:30000}")
  @Transactional(readOnly = true)
  public void republishRetryableCallbacks() {
    Instant retryBefore = Instant.now().minusSeconds(30);
    List<CallbackEventEntity> events =
        repository.findTop50ByProcessingStatusInAndProcessedAtBeforeOrderByReceivedAtAsc(
            List.of(
                CallbackProcessingStatus.PENDING.name(), CallbackProcessingStatus.FAILED.name()),
            retryBefore);
    for (CallbackEventEntity stored : events) {
      try {
        BillerOutcome outcome = BillerOutcome.valueOf(stored.getOutcome());
        if (outcome != BillerOutcome.CONFIRMED && outcome != BillerOutcome.REFUSED) {
          continue;
        }
        eventPublisher.publishEvent(
            new PaymentCallbackEvent(
                stored.getEventKey(),
                stored.getExternalEventId(),
                stored.getPaymentReference(),
                outcome,
                stored.getReasonCode(),
                null,
                null,
                stored.getProcessedAt()));
      } catch (IllegalArgumentException | NullPointerException ex) {
        log.warn(
            "Skipping retryable callback with invalid stored outcome: {}", stored.getEventKey());
      }
    }
  }
}
