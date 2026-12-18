package com.paylink.biller.callback.service;

import com.paylink.biller.callback.entity.CallbackEventEntity;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.payment.port.CallbackProcessingStatus;
import com.paylink.payment.port.CallbackProcessingStatusPort;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Biller-owned persistence behind the payment-owned callback processing status port. */
@Component
public class CallbackProcessingStatusAdapter implements CallbackProcessingStatusPort {

  private final CallbackEventRepository repository;

  public CallbackProcessingStatusAdapter(CallbackEventRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional
  public void markApplied(String eventKey) {
    update(eventKey, CallbackProcessingStatus.APPLIED, null, false);
  }

  @Override
  @Transactional
  public void markIgnored(String eventKey, String reasonCode) {
    update(eventKey, CallbackProcessingStatus.IGNORED, reasonCode, true);
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markFailed(String eventKey, String reasonCode) {
    update(eventKey, CallbackProcessingStatus.FAILED, reasonCode, false);
  }

  private void update(
      String eventKey, CallbackProcessingStatus status, String reasonCode, boolean conflict) {
    repository
        .findByEventKey(eventKey)
        .ifPresent(
            event -> {
              apply(event, status, reasonCode, conflict);
              repository.save(event);
            });
  }

  private static void apply(
      CallbackEventEntity event,
      CallbackProcessingStatus status,
      String reasonCode,
      boolean conflict) {
    event.setProcessingStatus(status.name());
    event.setProcessedAt(Instant.now());
    if (reasonCode != null && !reasonCode.isBlank()) {
      event.setReasonCode(reasonCode);
    }
    if (conflict) {
      event.setConflictFlag(true);
    }
  }
}
