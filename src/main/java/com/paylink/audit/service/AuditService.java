package com.paylink.audit.service;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.exception.InvalidAuditRecordException;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.model.AuditLog;
import com.paylink.audit.repository.AuditLogRepository;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for recording and querying immutable audit logs (US-25).
 *
 * <p>{@link #record(RecordAuditCommand)} uses {@link Propagation#MANDATORY} so every audit entry
 * joins the caller's atomic database transaction (AC-25.8). In later phases, Observer listeners
 * will invoke this service in response to domain events.
 */
@Service
public class AuditService {

  private final AuditLogRepository auditLogRepository;

  public AuditService(AuditLogRepository auditLogRepository) {
    this.auditLogRepository = auditLogRepository;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public AuditLogResponse record(RecordAuditCommand command) {
    validateCommand(command);
    AuditLog entry =
        AuditLog.builder()
            .actorType(command.actorType())
            .actorId(command.actorId())
            .actorName(command.actorName().trim())
            .action(command.action().trim())
            .entityType(command.entityType().trim())
            .entityId(command.entityId().trim())
            .reason(command.reason().trim())
            .beforeValue(command.beforeValue())
            .afterValue(command.afterValue())
            .financialOperationId(command.financialOperationId())
            .occurredAt(Instant.now())
            .build();
    AuditLog saved = auditLogRepository.save(entry);
    return AuditLogResponse.from(saved);
  }

  @Transactional(readOnly = true)
  public Page<AuditLogResponse> search(
      String entityType,
      String entityId,
      String action,
      Instant from,
      Instant to,
      Pageable pageable) {
    return auditLogRepository
        .search(
            normalizeFilter(entityType),
            normalizeFilter(entityId),
            normalizeFilter(action),
            from,
            to,
            pageable)
        .map(AuditLogResponse::from);
  }

  private static String normalizeFilter(String value) {
    return (value == null || value.isBlank()) ? null : value.trim();
  }

  private static void validateCommand(RecordAuditCommand command) {
    if (command == null) {
      throw new InvalidAuditRecordException("Audit command must not be null");
    }
    if (command.actorType() == null) {
      throw new InvalidAuditRecordException("actorType is required");
    }
    if (command.actorType() == ActorType.USER && command.actorId() == null) {
      throw new InvalidAuditRecordException("actorId is required for USER audit records");
    }
    if (command.actorType() == ActorType.SYSTEM && command.actorId() != null) {
      throw new InvalidAuditRecordException("actorId must be null for SYSTEM audit records");
    }
    requireNonBlank(command.actorName(), "actorName");
    requireNonBlank(command.action(), "action");
    requireNonBlank(command.entityType(), "entityType");
    requireNonBlank(command.entityId(), "entityId");
    requireNonBlank(command.reason(), "reason");
  }

  private static void requireNonBlank(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new InvalidAuditRecordException(fieldName + " is required");
    }
  }
}
