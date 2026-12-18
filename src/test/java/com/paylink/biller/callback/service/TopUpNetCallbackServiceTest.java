package com.paylink.biller.callback.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.paylink.biller.callback.entity.CallbackEventEntity;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.CallbackHandlingResult;
import com.paylink.biller.exception.CallbackException;
import com.paylink.biller.integration.http.SignatureUtil;
import com.paylink.biller.support.BillerTestFixtures;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.CallbackProcessingStatus;
import com.paylink.payment.port.PaymentCallbackEvent;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

class TopUpNetCallbackServiceTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private BillerIntegrationProperties properties;
  private CallbackEventRepository repository;
  private CallbackEventWriter writer;
  private ApplicationEventPublisher eventPublisher;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    repository = mock(CallbackEventRepository.class);
    writer = mock(CallbackEventWriter.class);
    eventPublisher = mock(ApplicationEventPublisher.class);
  }

  private TopUpNetCallbackService service(CallbackStateLookup lookup) {
    @SuppressWarnings("unchecked")
    ObjectProvider<CallbackStateLookup> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(lookup);
    return new TopUpNetCallbackService(properties, repository, writer, eventPublisher, provider);
  }

  private TopUpNetCallbackService serviceWithoutLookup() {
    return service(null);
  }

  private String payload(String reference, String status, String eventId) {
    ObjectNode json = MAPPER.createObjectNode();
    json.put("paymentReference", reference);
    json.put("status", status);
    json.put("eventId", eventId);
    return json.toString();
  }

  private String sign(String payload) {
    return SignatureUtil.hmacSha256Hex(
        BillerTestFixtures.CALLBACK_SECRET, payload.getBytes(StandardCharsets.UTF_8));
  }

  private CallbackEventEntity storedEvent(
      String processingStatus,
      String outcome,
      String eventKey,
      String externalEventId,
      String paymentReference,
      String payloadHash) {
    CallbackEventEntity stored = new CallbackEventEntity();
    stored.setEventKey(eventKey);
    stored.setExternalEventId(externalEventId);
    stored.setPaymentReference(paymentReference);
    stored.setOutcome(outcome);
    stored.setProcessingStatus(processingStatus);
    stored.setPayloadHash(payloadHash);
    stored.setProcessedAt(java.time.Instant.parse("2026-01-01T00:00:00Z"));
    return stored;
  }

  private String payloadHash(String body) {
    return SignatureUtil.sha256Hex(body.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void validSuccessCallbackIsRecordedAndPublished() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");

    CallbackHandlingResult result =
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.PROCESSED, result);
    ArgumentCaptor<CallbackEventEntity> saved = ArgumentCaptor.forClass(CallbackEventEntity.class);
    verify(writer).save(saved.capture());
    assertEquals("E:EVENT-1", saved.getValue().getEventKey());
    assertEquals("PAY-1", saved.getValue().getPaymentReference());
    assertEquals("CONFIRMED", saved.getValue().getOutcome());
    assertEquals(CallbackProcessingStatus.PENDING.name(), saved.getValue().getProcessingStatus());
    assertEquals(
        SignatureUtil.sha256Hex(body.getBytes(StandardCharsets.UTF_8)),
        saved.getValue().getPayloadHash());
    assertFalse(saved.getValue().isConflictFlag());
    assertFalse(body.contains(saved.getValue().getPayloadHash()));

    ArgumentCaptor<PaymentCallbackEvent> published =
        ArgumentCaptor.forClass(PaymentCallbackEvent.class);
    verify(eventPublisher).publishEvent(published.capture());
    assertEquals("PAY-1", published.getValue().paymentReference());
    assertEquals(BillerOutcome.CONFIRMED, published.getValue().outcome());
  }

  @Test
  void invalidSignatureIsRejectedWithoutRecording() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");

    CallbackException exception =
        assertThrows(
            CallbackException.class,
            () -> serviceWithoutLookup().handle("wrong", body.getBytes(StandardCharsets.UTF_8)));

    assertEquals("CALLBACK_UNAUTHENTICATED", exception.getCode());
    verifyNoInteractions(repository, writer, eventPublisher);
  }

  @Test
  void missingSecretFailsClosed() {
    properties.getTopupnet().setCallbackSecret("");
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");

    CallbackException exception =
        assertThrows(
            CallbackException.class,
            () -> serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8)));

    assertEquals("CALLBACK_UNAUTHENTICATED", exception.getCode());
  }

  @Test
  void repeatedEventKeyIsIgnoredAsDuplicate() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");
    when(repository.findByEventKey("E:EVENT-1"))
        .thenReturn(
            Optional.of(
                storedEvent(
                    CallbackProcessingStatus.APPLIED.name(),
                    "CONFIRMED",
                    "E:EVENT-1",
                    "EVENT-1",
                    "PAY-1",
                    payloadHash(body))));

    CallbackHandlingResult result =
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.DUPLICATE, result);
    verify(writer, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void failedProcessingIsRepublishedOnProviderRetry() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");
    when(repository.findByEventKey("E:EVENT-1"))
        .thenReturn(
            Optional.of(
                storedEvent(
                    CallbackProcessingStatus.FAILED.name(),
                    "CONFIRMED",
                    "E:EVENT-1",
                    "EVENT-1",
                    "PAY-1",
                    payloadHash(body))));

    CallbackHandlingResult result =
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.DUPLICATE, result);
    ArgumentCaptor<PaymentCallbackEvent> published =
        ArgumentCaptor.forClass(PaymentCallbackEvent.class);
    verify(eventPublisher).publishEvent(published.capture());
    assertEquals("E:EVENT-1", published.getValue().eventKey());
    assertEquals(BillerOutcome.CONFIRMED, published.getValue().outcome());
    assertEquals("PAY-1", published.getValue().paymentReference());
  }

  @Test
  void appliedDuplicateIsNotRepublished() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");
    when(repository.findByEventKey("E:EVENT-1"))
        .thenReturn(
            Optional.of(
                storedEvent(
                    CallbackProcessingStatus.APPLIED.name(),
                    "CONFIRMED",
                    "E:EVENT-1",
                    "EVENT-1",
                    "PAY-1",
                    payloadHash(body))));

    assertEquals(
        CallbackHandlingResult.DUPLICATE,
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8)));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void concurrentDuplicateIsCaughtFromUniqueConstraint() {
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");
    doThrow(new DataIntegrityViolationException("duplicate event key"))
        .when(writer)
        .save(any(CallbackEventEntity.class));
    when(repository.findByEventKey("E:EVENT-1"))
        .thenReturn(
            Optional.of(
                storedEvent(
                    CallbackProcessingStatus.PENDING.name(),
                    "CONFIRMED",
                    "E:EVENT-1",
                    "EVENT-1",
                    "PAY-1",
                    payloadHash(body))));

    CallbackHandlingResult result =
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.DUPLICATE, result);
    ArgumentCaptor<PaymentCallbackEvent> published =
        ArgumentCaptor.forClass(PaymentCallbackEvent.class);
    verify(eventPublisher).publishEvent(published.capture());
    assertEquals("E:EVENT-1", published.getValue().eventKey());
  }

  @Test
  void reusedEventIdWithDifferentPayloadIsMarkedAsConflict() {
    String original = payload("PAY-1", "SUCCESS", "EVENT-1");
    String conflicting = payload("PAY-2", "SUCCESS", "EVENT-1");
    CallbackEventEntity stored =
        storedEvent(
            CallbackProcessingStatus.APPLIED.name(),
            "CONFIRMED",
            "E:EVENT-1",
            "EVENT-1",
            "PAY-1",
            payloadHash(original));
    when(repository.findByEventKey("E:EVENT-1")).thenReturn(Optional.of(stored));

    CallbackHandlingResult result =
        serviceWithoutLookup()
            .handle(sign(conflicting), conflicting.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.DUPLICATE, result);
    verify(repository).save(stored);
    assertTrue(stored.isConflictFlag());
    assertEquals("EVENT_ID_PAYLOAD_CONFLICT", stored.getReasonCode());
    verifyNoInteractions(eventPublisher);
    verify(writer, never()).save(any());
  }

  @Test
  void callbackConflictingWithFinalStateIsRecordedButNotPublished() {
    CallbackStateLookup lookup = mock(CallbackStateLookup.class);
    when(lookup.findByReference("PAY-1"))
        .thenReturn(Optional.of(new CallbackStateLookup.CallbackPaymentState("COMPLETED", true)));
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");

    CallbackHandlingResult result =
        service(lookup).handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.IGNORED, result);
    ArgumentCaptor<CallbackEventEntity> saved = ArgumentCaptor.forClass(CallbackEventEntity.class);
    verify(writer).save(saved.capture());
    assertTrue(saved.getValue().isConflictFlag());
    assertEquals("CALLBACK_CONFLICTS_WITH_FINAL_STATE", saved.getValue().getReasonCode());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void unknownPaymentReferenceIsIgnored() {
    CallbackStateLookup lookup = mock(CallbackStateLookup.class);
    when(lookup.findByReference("PAY-1")).thenReturn(Optional.empty());
    String body = payload("PAY-1", "SUCCESS", "EVENT-1");

    assertEquals(
        CallbackHandlingResult.IGNORED,
        service(lookup).handle(sign(body), body.getBytes(StandardCharsets.UTF_8)));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void acceptedAndUnmappedStatusesAreNotDefiniteStateChanges() {
    String accepted = payload("PAY-1", "ACCEPTED", "EVENT-A");
    assertEquals(
        CallbackHandlingResult.IGNORED,
        serviceWithoutLookup().handle(sign(accepted), accepted.getBytes(StandardCharsets.UTF_8)));
    ArgumentCaptor<CallbackEventEntity> saved = ArgumentCaptor.forClass(CallbackEventEntity.class);
    verify(writer).save(saved.capture());
    assertEquals("ACCEPTED", saved.getValue().getOutcome());
    assertEquals(CallbackHandlingResult.IGNORED.name(), saved.getValue().getProcessingStatus());
    assertEquals("CALLBACK_ACCEPTED_NO_STATE_CHANGE", saved.getValue().getReasonCode());
    assertFalse(saved.getValue().isConflictFlag());

    String unmapped = payload("PAY-1", "FUTURE_STATUS", "EVENT-U");
    assertEquals(
        CallbackHandlingResult.IGNORED,
        serviceWithoutLookup().handle(sign(unmapped), unmapped.getBytes(StandardCharsets.UTF_8)));
    ArgumentCaptor<CallbackEventEntity> saved2 = ArgumentCaptor.forClass(CallbackEventEntity.class);
    verify(writer, org.mockito.Mockito.times(2)).save(saved2.capture());
    CallbackEventEntity unmappedEvent = saved2.getAllValues().get(1);
    assertEquals("UNKNOWN", unmappedEvent.getOutcome());
    assertEquals("CALLBACK_STATUS_UNMAPPED", unmappedEvent.getReasonCode());
    assertTrue(unmappedEvent.isConflictFlag());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void failedCallbackMapsToRefusedAndPublishesEvent() {
    ArgumentCaptor<CallbackEventEntity> saved = ArgumentCaptor.forClass(CallbackEventEntity.class);
    ArgumentCaptor<PaymentCallbackEvent> published =
        ArgumentCaptor.forClass(PaymentCallbackEvent.class);

    String body = payload("PAY-2", "FAILED", "EVENT-FAILED");
    CallbackHandlingResult result =
        serviceWithoutLookup().handle(sign(body), body.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.PROCESSED, result);
    verify(writer).save(saved.capture());
    verify(eventPublisher).publishEvent(published.capture());
    assertEquals("REFUSED", saved.getValue().getOutcome());
    assertEquals(CallbackProcessingStatus.PENDING.name(), saved.getValue().getProcessingStatus());
    assertEquals(BillerOutcome.REFUSED, published.getValue().outcome());
    assertEquals("PAY-2", published.getValue().paymentReference());
  }

  @Test
  void callbackWithoutEventIdUsesHashFallbackAndRepublishesPendingDuplicate() {
    String payload = "{\"paymentReference\":\"PAY-1\",\"status\":\"SUCCESS\"}";
    String payloadHash = SignatureUtil.sha256Hex(payload.getBytes(StandardCharsets.UTF_8));
    String expectedKey = "H:" + payloadHash;
    when(repository.findByEventKey(expectedKey))
        .thenReturn(
            Optional.empty(),
            Optional.of(
                storedEvent(
                    CallbackProcessingStatus.PENDING.name(),
                    "CONFIRMED",
                    expectedKey,
                    null,
                    "PAY-1",
                    payloadHash)));

    CallbackHandlingResult first =
        serviceWithoutLookup().handle(sign(payload), payload.getBytes(StandardCharsets.UTF_8));
    CallbackHandlingResult second =
        serviceWithoutLookup().handle(sign(payload), payload.getBytes(StandardCharsets.UTF_8));

    assertEquals(CallbackHandlingResult.PROCESSED, first);
    assertEquals(CallbackHandlingResult.DUPLICATE, second);
    verify(writer)
        .save(org.mockito.ArgumentMatchers.argThat(e -> expectedKey.equals(e.getEventKey())));
    // The duplicate is retryable because the stored callback is still PENDING.
    verify(eventPublisher, org.mockito.Mockito.times(2))
        .publishEvent(any(PaymentCallbackEvent.class));
  }

  @Test
  void malformedAndIncompletePayloadsAreRejected() {
    String malformed = "{not-json";
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                CallbackException.class,
                () ->
                    serviceWithoutLookup()
                        .handle(sign(malformed), malformed.getBytes(StandardCharsets.UTF_8)))
            .getCode());

    ObjectNode missingStatus = MAPPER.createObjectNode();
    missingStatus.put("paymentReference", "PAY-1");
    String body = missingStatus.toString();
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                CallbackException.class,
                () ->
                    serviceWithoutLookup()
                        .handle(sign(body), body.getBytes(StandardCharsets.UTF_8)))
            .getCode());
    verifyNoInteractions(writer, eventPublisher);
  }
}
