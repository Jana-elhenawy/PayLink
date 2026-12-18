package com.paylink.payment.fraud.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Temporary velocity block applied after excessive payment attempts. */
@Entity
@Table(name = "velocity_blocks")
public class VelocityBlock {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private Integer userId;

  @Column(name = "blocked_until", nullable = false, columnDefinition = "datetime2")
  private Instant blockedUntil;

  @Column(name = "reason_code", nullable = false, length = 64, columnDefinition = "varchar(64)")
  private String reasonCode;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  protected VelocityBlock() {}

  private VelocityBlock(Integer userId, Instant blockedUntil, String reasonCode, Instant now) {
    this.userId = userId;
    this.blockedUntil = blockedUntil;
    this.reasonCode = reasonCode;
    this.createdAt = now;
  }

  public static VelocityBlock create(
      Integer userId, Instant blockedUntil, String reasonCode, Instant now) {
    if (userId == null || blockedUntil == null || reasonCode == null || reasonCode.isBlank()) {
      throw new IllegalArgumentException("Velocity block fields must not be null or blank");
    }
    return new VelocityBlock(userId, blockedUntil, reasonCode, now);
  }

  public Integer getId() {
    return id;
  }

  public Integer getUserId() {
    return userId;
  }

  public Instant getBlockedUntil() {
    return blockedUntil;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
