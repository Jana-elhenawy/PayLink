package com.paylink.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Immutable audit entry recording each payment lifecycle state transition. */
@Entity
@Table(name = "payment_state_transitions")
public class PaymentStateTransition {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false, updatable = false)
  private Payment payment;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_state", length = 30, updatable = false, columnDefinition = "varchar(30)")
  private PaymentStatus fromState;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "to_state",
      nullable = false,
      length = 30,
      updatable = false,
      columnDefinition = "varchar(30)")
  private PaymentStatus toState;

  @Column(
      name = "trigger_event",
      nullable = false,
      length = 100,
      updatable = false,
      columnDefinition = "varchar(100)")
  private String triggerEvent;

  @Column(name = "reason", length = 255, updatable = false, columnDefinition = "varchar(255)")
  private String reason;

  @Column(
      name = "transitioned_at",
      nullable = false,
      updatable = false,
      columnDefinition = "datetime2")
  private Instant transitionedAt;

  protected PaymentStateTransition() {}

  PaymentStateTransition(
      Payment payment,
      PaymentStatus fromState,
      PaymentStatus toState,
      String triggerEvent,
      String reason,
      Instant transitionedAt) {
    this.payment = payment;
    this.fromState = fromState;
    this.toState = toState;
    this.triggerEvent = triggerEvent;
    this.reason = reason;
    this.transitionedAt = transitionedAt;
  }

  public Integer getId() {
    return id;
  }

  public PaymentStatus getFromState() {
    return fromState;
  }

  public PaymentStatus getToState() {
    return toState;
  }

  public String getTriggerEvent() {
    return triggerEvent;
  }

  public String getReason() {
    return reason;
  }

  public Instant getTransitionedAt() {
    return transitionedAt;
  }
}
