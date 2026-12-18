package com.paylink.biller.callback.service;

import com.paylink.biller.callback.entity.CallbackEventEntity;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a callback idempotency record in its own transaction.
 *
 * <p>A unique key violation in this transaction can be caught by the caller without marking the
 * callback-handling workflow as rollback-only. That is what makes duplicate callbacks safe under
 * concurrency.
 */
@Component
@Profile("billers")
public class CallbackEventWriter {

  private final CallbackEventRepository repository;

  public CallbackEventWriter(CallbackEventRepository repository) {
    this.repository = repository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void save(CallbackEventEntity event) {
    repository.saveAndFlush(event);
  }
}
