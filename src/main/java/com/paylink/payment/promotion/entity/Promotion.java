package com.paylink.payment.promotion.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;

/** Promotion window that can waive the service fee for a biller. */
@Entity
@Table(name = "promotions")
public class Promotion {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(
      name = "biller_code",
      nullable = false,
      length = 50,
      updatable = false,
      columnDefinition = "varchar(50)")
  private String billerCode;

  @Column(
      name = "promotion_name",
      nullable = false,
      length = 100,
      updatable = false,
      columnDefinition = "nvarchar(100)")
  private String promotionName;

  @Column(name = "start_time", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant startTime;

  @Column(name = "end_time", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant endTime;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2")
  private Instant updatedAt;

  protected Promotion() {}

  private Promotion(
      String billerCode,
      String promotionName,
      Instant startTime,
      Instant endTime,
      boolean active,
      Instant now) {
    this.billerCode = billerCode.trim().toUpperCase(Locale.ROOT);
    this.promotionName = promotionName.trim();
    this.startTime = startTime;
    this.endTime = endTime;
    this.active = active;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public static Promotion create(
      String billerCode, String promotionName, Instant startTime, Instant endTime, boolean active) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    if (promotionName == null || promotionName.isBlank()) {
      throw new IllegalArgumentException("promotionName must not be blank");
    }
    if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
      throw new IllegalArgumentException("Promotion endTime must be after startTime");
    }
    return new Promotion(billerCode, promotionName, startTime, endTime, active, Instant.now());
  }

  public boolean isActiveAt(Instant instant) {
    return active && !instant.isBefore(startTime) && !instant.isAfter(endTime);
  }

  public Integer getId() {
    return id;
  }

  public String getBillerCode() {
    return billerCode;
  }

  public String getPromotionName() {
    return promotionName;
  }

  public Instant getStartTime() {
    return startTime;
  }

  public Instant getEndTime() {
    return endTime;
  }

  public boolean isActive() {
    return active;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
