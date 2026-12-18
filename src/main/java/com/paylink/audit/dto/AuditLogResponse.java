package com.paylink.audit.dto;

import com.paylink.audit.model.ActorType;
import com.paylink.audit.model.AuditLog;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Read-only API representation of an {@link AuditLog} entry. */
@Schema(description = "Immutable audit log entry")
public record AuditLogResponse(
    @Schema(description = "Internal audit log ID", example = "1") Integer id,
    @Schema(description = "Actor category", example = "USER") ActorType actorType,
    @Schema(description = "Internal user ID when actorType is USER", example = "30")
        Integer actorId,
    @Schema(description = "Actor display identifier", example = "support#30") String actorName,
    @Schema(description = "Audited action code", example = "ACCOUNT_BLOCKED") String action,
    @Schema(description = "Target entity type", example = "USER_ACCOUNT") String entityType,
    @Schema(description = "Target entity identifier", example = "42") String entityId,
    @Schema(description = "Human-readable reason for the action", example = "Suspicious activity")
        String reason,
    @Schema(description = "State snapshot before the change", example = "blocked=false")
        String beforeValue,
    @Schema(description = "State snapshot after the change", example = "blocked=true")
        String afterValue,
    @Schema(
            description = "Correlated financial operation UUID when applicable",
            example = "550e8400-e29b-41d4-a716-446655440000")
        UUID financialOperationId,
    @Schema(description = "UTC timestamp when the event occurred", example = "2026-12-15T12:00:00Z")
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
