package com.paylink.audit.dto;

import com.paylink.audit.model.ActorType;
import com.paylink.audit.model.AuditLog;
import java.time.Instant;
import java.util.UUID;

/** Read-only API representation of an {@link AuditLog} entry. */
public record AuditLogResponse(
    Integer id,
    ActorType actorType,
    Integer actorId,
    String actorName,
    String action,
    String entityType,
    String entityId,
    String reason,
    String beforeValue,
    String afterValue,
    UUID financialOperationId,
    Instant occurredAt) {

  public static AuditLogResponse from(AuditLog entity) {
    return new AuditLogResponse(
        entity.getId(),
        entity.getActorType(),
        entity.getActorId(),
        entity.getActorName(),
        entity.getAction(),
        entity.getEntityType(),
        entity.getEntityId(),
        entity.getReason(),
        entity.getBeforeValue(),
        entity.getAfterValue(),
        entity.getFinancialOperationId(),
        entity.getOccurredAt());
  }
}
