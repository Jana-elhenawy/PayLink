package com.paylink.audit.dto;

import com.paylink.audit.model.ActorType;
import java.util.UUID;

/** Command object describing an audit event to persist within the caller's transaction. */
public record RecordAuditCommand(
    ActorType actorType,
    Integer actorId,
    String actorName,
    String action,
    String entityType,
    String entityId,
    String reason,
    String beforeValue,
    String afterValue,
    UUID financialOperationId) {

  public static RecordAuditCommand forUser(
      Integer actorId,
      String actorName,
      String action,
      String entityType,
      String entityId,
      String reason,
      String beforeValue,
      String afterValue) {
    return new RecordAuditCommand(
        ActorType.USER,
        actorId,
        actorName,
        action,
        entityType,
        entityId,
        reason,
        beforeValue,
        afterValue,
        null);
  }

  public static RecordAuditCommand forSystem(
      String componentName,
      String action,
      String entityType,
      String entityId,
      String reason,
      UUID financialOperationId,
      String beforeValue,
      String afterValue) {
    return new RecordAuditCommand(
        ActorType.SYSTEM,
        null,
        componentName,
        action,
        entityType,
        entityId,
        reason,
        beforeValue,
        afterValue,
        financialOperationId);
  }
}
