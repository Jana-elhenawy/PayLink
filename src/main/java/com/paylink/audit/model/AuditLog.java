package com.paylink.audit.model;

import com.paylink.audit.exception.AuditImmutableException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Immutable append-only audit log entry (US-25, AC-25.3).
 *
 * <p>Uses a Builder and static Factory methods ({@link #userAction}, {@link #systemAction}, {@link
 * #financialOperation}) so every {@code AuditLog} is constructed in a valid, complete state without
 * exposing setters. In later phases, the Observer pattern (Spring application event listeners)
 * feeds domain events into {@code AuditService} to create these records asynchronously or within
 * the publishing transaction.
 */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "audit_log_id", nullable = false)
  private Integer id;

  @Enumerated(EnumType.STRING)
  @Column(name = "actor_type", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private ActorType actorType;

  @Column(name = "actor_id")
  private Integer actorId;

  @Column(name = "actor_name", nullable = false, length = 150, columnDefinition = "nvarchar(150)")
  private String actorName;

  @Column(name = "action", nullable = false, length = 80, columnDefinition = "varchar(80)")
  private String action;

  @Column(name = "entity_type", nullable = false, length = 80, columnDefinition = "varchar(80)")
  private String entityType;

  @Column(name = "entity_id", nullable = false, length = 100, columnDefinition = "varchar(100)")
  private String entityId;

  @Column(name = "reason", nullable = false, length = 500, columnDefinition = "nvarchar(500)")
  private String reason;

  @Column(name = "before_value", columnDefinition = "nvarchar(max)")
  private String beforeValue;

  @Column(name = "after_value", columnDefinition = "nvarchar(max)")
  private String afterValue;

  @Column(name = "financial_operation_id", columnDefinition = "uniqueidentifier")
  private UUID financialOperationId;

  @Column(name = "occurred_at", nullable = false, columnDefinition = "datetime2(3)")
  private Instant occurredAt;

  protected AuditLog() {}

  private AuditLog(Builder builder) {
    this.actorType = builder.actorType;
    this.actorId = builder.actorId;
    this.actorName = builder.actorName;
    this.action = builder.action;
    this.entityType = builder.entityType;
    this.entityId = builder.entityId;
    this.reason = builder.reason;
    this.beforeValue = builder.beforeValue;
    this.afterValue = builder.afterValue;
    this.financialOperationId = builder.financialOperationId;
    this.occurredAt = builder.occurredAt != null ? builder.occurredAt : Instant.now();
  }

  public static Builder builder() {
    return new Builder();
  }

  /** Factory method for an administrative or user-initiated action. */
  public static AuditLog userAction(
      Integer actorId,
      String actorName,
      String action,
      String entityType,
      String entityId,
      String reason,
      String beforeValue,
      String afterValue) {
    return builder()
        .actorType(ActorType.USER)
        .actorId(actorId)
        .actorName(actorName)
        .action(action)
        .entityType(entityType)
        .entityId(entityId)
        .reason(reason)
        .beforeValue(beforeValue)
        .afterValue(afterValue)
        .build();
  }

  /** Factory method for an automated system action without a financial operation ID. */
  public static AuditLog systemAction(
      String componentName,
      String action,
      String entityType,
      String entityId,
      String reason,
      String beforeValue,
      String afterValue) {
    return builder()
        .actorType(ActorType.SYSTEM)
        .actorName(componentName)
        .action(action)
        .entityType(entityType)
        .entityId(entityId)
        .reason(reason)
        .beforeValue(beforeValue)
        .afterValue(afterValue)
        .build();
  }

  /** Factory method for a money-movement audit record linked by financialOperationId. */
  public static AuditLog financialOperation(
      ActorType actorType,
      Integer actorId,
      String actorName,
      String action,
      String entityType,
      String entityId,
      String reason,
      UUID financialOperationId,
      String beforeValue,
      String afterValue) {
    return builder()
        .actorType(actorType)
        .actorId(actorId)
        .actorName(actorName)
        .action(action)
        .entityType(entityType)
        .entityId(entityId)
        .reason(reason)
        .financialOperationId(financialOperationId)
        .beforeValue(beforeValue)
        .afterValue(afterValue)
        .build();
  }

  @PreUpdate
  void preventUpdate() {
    throw new AuditImmutableException("Audit records cannot be modified (AC-25.3)");
  }

  @PreRemove
  void preventDelete() {
    throw new AuditImmutableException("Audit records cannot be deleted (AC-25.3)");
  }

  public Integer getId() {
    return id;
  }

  public ActorType getActorType() {
    return actorType;
  }

  public Integer getActorId() {
    return actorId;
  }

  public String getActorName() {
    return actorName;
  }

  public String getAction() {
    return action;
  }

  public String getEntityType() {
    return entityType;
  }

  public String getEntityId() {
    return entityId;
  }

  public String getReason() {
    return reason;
  }

  public String getBeforeValue() {
    return beforeValue;
  }

  public String getAfterValue() {
    return afterValue;
  }

  public UUID getFinancialOperationId() {
    return financialOperationId;
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  /** Fluent builder for {@link AuditLog}. */
  public static final class Builder {

    private ActorType actorType;
    private Integer actorId;
    private String actorName;
    private String action;
    private String entityType;
    private String entityId;
    private String reason;
    private String beforeValue;
    private String afterValue;
    private UUID financialOperationId;
    private Instant occurredAt;

    private Builder() {}

    public Builder actorType(ActorType actorType) {
      this.actorType = actorType;
      return this;
    }

    public Builder actorId(Integer actorId) {
      this.actorId = actorId;
      return this;
    }

    public Builder actorName(String actorName) {
      this.actorName = actorName;
      return this;
    }

    public Builder action(String action) {
      this.action = action;
      return this;
    }

    public Builder entityType(String entityType) {
      this.entityType = entityType;
      return this;
    }

    public Builder entityId(String entityId) {
      this.entityId = entityId;
      return this;
    }

    public Builder reason(String reason) {
      this.reason = reason;
      return this;
    }

    public Builder beforeValue(String beforeValue) {
      this.beforeValue = beforeValue;
      return this;
    }

    public Builder afterValue(String afterValue) {
      this.afterValue = afterValue;
      return this;
    }

    public Builder financialOperationId(UUID financialOperationId) {
      this.financialOperationId = financialOperationId;
      return this;
    }

    public Builder occurredAt(Instant occurredAt) {
      this.occurredAt = occurredAt;
      return this;
    }

    public AuditLog build() {
      return new AuditLog(this);
    }
  }
}
