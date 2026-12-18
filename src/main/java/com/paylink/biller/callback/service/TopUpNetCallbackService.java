package com.paylink.biller.callback.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylink.biller.callback.entity.CallbackEventEntity;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.CallbackHandlingResult;
import com.paylink.biller.exception.CallbackException;
import com.paylink.biller.integration.http.SignatureUtil;
import com.paylink.biller.integration.topupnet.TopUpNetAdapter;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.CallbackProcessingStatus;
import com.paylink.payment.port.PaymentCallbackEvent;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authenticates, de-duplicates and normalizes TopUpNet callbacks. */
@Service
@Profile("billers")
public class TopUpNetCallbackService {

  private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackService.class);

  private final BillerIntegrationProperties properties;
  private final CallbackEventRepository repository;
  private final CallbackEventWriter writer;
  private final ApplicationEventPublisher eventPublisher;
  private final ObjectProvider<CallbackStateLookup> stateLookup;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public TopUpNetCallbackService(
      BillerIntegrationProperties properties,
      CallbackEventRepository repository,
      CallbackEventWriter writer,
      ApplicationEventPublisher eventPublisher,
      ObjectProvider<CallbackStateLookup> stateLookup) {
    this.properties = properties;
    this.repository = repository;
    this.writer = writer;
    this.eventPublisher = eventPublisher;
    this.stateLookup = stateLookup;
  }

  @Transactional
  public CallbackHandlingResult handle(String providedSignature, byte[] rawPayload) {
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    String secret = config.getCallbackSecret();
    if (secret == null || secret.isBlank()) {
      throw CallbackException.unauthenticated();
    }
    String expected = SignatureUtil.hmacSha256Hex(secret, rawPayload);
    if (!SignatureUtil.constantTimeEquals(expected, providedSignature)) {
      throw CallbackException.unauthenticated();
    }

    JsonNode json;
    try {
      json = objectMapper.readTree(rawPayload);
    } catch (Exception ex) {
      throw CallbackException.invalid("Callback payload is not valid JSON");
    }

    String paymentReference = text(json, config.getPaymentReferenceField());
    String status = text(json, config.getStatusField());
    if (paymentReference == null || paymentReference.isBlank()) {
      throw CallbackException.invalid("Callback payment reference is required");
    }
    if (status == null || status.isBlank()) {
      throw CallbackException.invalid("Callback status is required");
    }
    String externalEventId = text(json, config.getEventIdField());
    String eventKey =
        externalEventId != null && !externalEventId.isBlank()
            ? "E:" + externalEventId
            : "H:" + SignatureUtil.sha256Hex(rawPayload);
    String payloadHash = SignatureUtil.sha256Hex(rawPayload);

    Optional<CallbackEventEntity> existing = repository.findByEventKey(eventKey);
    if (existing.isPresent()) {
      return handleExisting(existing.get(), payloadHash);
    }

    BillerOutcome outcome = mapOutcome(config, status);
    if (outcome == BillerOutcome.ACCEPTED) {
      return recordAndReturn(
          eventKey,
          externalEventId,
          paymentReference,
          outcome,
          rawPayload,
          json,
          CallbackHandlingResult.IGNORED,
          CallbackProcessingStatus.IGNORED,
          "CALLBACK_ACCEPTED_NO_STATE_CHANGE",
          false);
    }
    if (outcome == BillerOutcome.UNKNOWN) {
      return recordAndReturn(
          eventKey,
          externalEventId,
          paymentReference,
          outcome,
          rawPayload,
          json,
          CallbackHandlingResult.IGNORED,
          CallbackProcessingStatus.IGNORED,
          "CALLBACK_STATUS_UNMAPPED",
          true);
    }

    CallbackStateLookup lookup = stateLookup.getIfAvailable();
    if (lookup != null) {
      Optional<CallbackStateLookup.CallbackPaymentState> current =
          lookup.findByReference(paymentReference);
      if (current.isEmpty()) {
        return recordAndReturn(
            eventKey,
            externalEventId,
            paymentReference,
            outcome,
            rawPayload,
            json,
            CallbackHandlingResult.IGNORED,
            CallbackProcessingStatus.IGNORED,
            "PAYMENT_REFERENCE_UNKNOWN",
            true);
      }
      if (current.get().finalState()) {
        return recordAndReturn(
            eventKey,
            externalEventId,
            paymentReference,
            outcome,
            rawPayload,
            json,
            CallbackHandlingResult.IGNORED,
            CallbackProcessingStatus.IGNORED,
            "CALLBACK_CONFLICTS_WITH_FINAL_STATE",
            true);
      }
    }

    CallbackHandlingResult recorded =
        recordAndReturn(
            eventKey,
            externalEventId,
            paymentReference,
            outcome,
            rawPayload,
            json,
            CallbackHandlingResult.PROCESSED,
            CallbackProcessingStatus.PENDING,
            null,
            false);
    if (recorded == CallbackHandlingResult.PROCESSED) {
      eventPublisher.publishEvent(
          new PaymentCallbackEvent(
              eventKey,
              externalEventId,
              paymentReference,
              outcome,
              text(json, "errorCode"),
              text(json, "errorMessage"),
              null,
              Instant.now()));
    }
    return recorded;
  }

  private CallbackHandlingResult handleExisting(CallbackEventEntity stored, String incomingHash) {
    if (!incomingHash.equals(stored.getPayloadHash())) {
      stored.setConflictFlag(true);
      stored.setReasonCode("EVENT_ID_PAYLOAD_CONFLICT");
      repository.save(stored);
      log.warn("TopUpNet reused callback event ID with a different payload");
      return CallbackHandlingResult.DUPLICATE;
    }
    republishIfRetryable(stored);
    return CallbackHandlingResult.DUPLICATE;
  }

  private CallbackHandlingResult recordAndReturn(
      String eventKey,
      String externalEventId,
      String paymentReference,
      BillerOutcome outcome,
      byte[] rawPayload,
      JsonNode json,
      CallbackHandlingResult result,
      CallbackProcessingStatus processingStatus,
      String reasonCode,
      boolean conflict) {
    Instant now = Instant.now();
    CallbackEventEntity event = new CallbackEventEntity();
    event.setEventId(UUID.randomUUID());
    event.setEventKey(eventKey);
    event.setExternalEventId(externalEventId);
    event.setPaymentReference(paymentReference);
    event.setProviderCode(TopUpNetAdapter.PROVIDER_CODE);
    event.setOutcome(outcome == null ? "UNMAPPED" : outcome.name());
    event.setProcessingStatus(processingStatus.name());
    event.setPayloadHash(SignatureUtil.sha256Hex(rawPayload));
    event.setReasonCode(reasonCode != null ? reasonCode : text(json, "errorCode"));
    event.setConflictFlag(conflict);
    event.setReceivedAt(now);
    event.setProcessedAt(now);
    try {
      writer.save(event);
    } catch (DataIntegrityViolationException ex) {
      Optional<CallbackEventEntity> stored = repository.findByEventKey(eventKey);
      if (stored.isPresent()) {
        return handleExisting(stored.get(), event.getPayloadHash());
      }
      log.warn("Concurrent callback insert failed before the stored event became visible");
      return CallbackHandlingResult.DUPLICATE;
    }
    return result;
  }

  private void republishIfRetryable(CallbackEventEntity stored) {
    CallbackProcessingStatus status;
    try {
      status = CallbackProcessingStatus.valueOf(stored.getProcessingStatus());
    } catch (IllegalArgumentException | NullPointerException ex) {
      return;
    }
    if (status != CallbackProcessingStatus.PENDING && status != CallbackProcessingStatus.FAILED) {
      return;
    }
    BillerOutcome outcome;
    try {
      outcome = BillerOutcome.valueOf(stored.getOutcome());
    } catch (IllegalArgumentException | NullPointerException ex) {
      return;
    }
    if (outcome != BillerOutcome.CONFIRMED && outcome != BillerOutcome.REFUSED) {
      return;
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
  }

  private static BillerOutcome mapOutcome(
      BillerIntegrationProperties.TopUpNet config, String status) {
    String normalized = status.trim().toUpperCase(Locale.ROOT);
    if (config.getSuccessValues().contains(normalized)) {
      return BillerOutcome.CONFIRMED;
    }
    if (config.getFailedValues().contains(normalized)) {
      return BillerOutcome.REFUSED;
    }
    if (config.getAcceptedValues().contains(normalized)) {
      return BillerOutcome.ACCEPTED;
    }
    return BillerOutcome.UNKNOWN;
  }

  private static String text(JsonNode json, String fieldName) {
    JsonNode node = json == null || fieldName == null ? null : json.get(fieldName);
    return node == null || node.isNull() ? null : node.asText();
  }
}
