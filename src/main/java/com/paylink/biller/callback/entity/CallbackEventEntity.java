package com.paylink.biller.callback.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Idempotency record for one provider callback. Raw callback payloads are never stored. */
@Entity
@Table(name = "CALLBACK_EVENT")
public class CallbackEventEntity {

  @Id
  @Column(name = "event_id", nullable = false)
  private UUID eventId;

  @Column(
      name = "event_key",
      nullable = false,
      length = 128,
      unique = true,
      columnDefinition = "varchar(128)")
  private String eventKey;

  @Column(name = "external_event_id", length = 128, columnDefinition = "varchar(128)")
  private String externalEventId;

  @Column(
      name = "payment_reference",
      nullable = false,
      length = 64,
      columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(name = "provider_code", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String providerCode;

  @Column(name = "outcome", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private String outcome;

  @Column(
      name = "processing_status",
      nullable = false,
      length = 20,
      columnDefinition = "varchar(20)")
  private String processingStatus;

  @Column(name = "payload_hash", nullable = false, length = 64, columnDefinition = "varchar(64)")
  private String payloadHash;

  @Column(name = "reason_code", length = 64, columnDefinition = "varchar(64)")
  private String reasonCode;

  @Column(name = "conflict_flag", nullable = false)
  private boolean conflictFlag;

  @Column(name = "received_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant receivedAt;

  @Column(name = "processed_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant processedAt;

  public UUID getEventId() {
    return eventId;
  }

  public void setEventId(UUID eventId) {
    this.eventId = eventId;
  }

  public String getEventKey() {
    return eventKey;
  }

  public void setEventKey(String eventKey) {
    this.eventKey = eventKey;
  }

  public String getExternalEventId() {
    return externalEventId;
  }

  public void setExternalEventId(String externalEventId) {
    this.externalEventId = externalEventId;
  }

  public String getPaymentReference() {
    return paymentReference;
  }

  public void setPaymentReference(String paymentReference) {
    this.paymentReference = paymentReference;
  }

  public String getProviderCode() {
    return providerCode;
  }

  public void setProviderCode(String providerCode) {
    this.providerCode = providerCode;
  }

  public String getOutcome() {
    return outcome;
  }

  public void setOutcome(String outcome) {
    this.outcome = outcome;
  }

  public String getProcessingStatus() {
    return processingStatus;
  }

  public void setProcessingStatus(String processingStatus) {
    this.processingStatus = processingStatus;
  }

  public String getPayloadHash() {
    return payloadHash;
  }

  public void setPayloadHash(String payloadHash) {
    this.payloadHash = payloadHash;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public void setReasonCode(String reasonCode) {
    this.reasonCode = reasonCode;
  }

  public boolean isConflictFlag() {
    return conflictFlag;
  }

  public void setConflictFlag(boolean conflictFlag) {
    this.conflictFlag = conflictFlag;
  }

  public Instant getReceivedAt() {
    return receivedAt;
  }

  public void setReceivedAt(Instant receivedAt) {
    this.receivedAt = receivedAt;
  }

  public Instant getProcessedAt() {
    return processedAt;
  }

  public void setProcessedAt(Instant processedAt) {
    this.processedAt = processedAt;
  }
}
