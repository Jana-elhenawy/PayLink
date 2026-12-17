package com.paylink.payment.usage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

/** Daily bill-payment usage per user, used to enforce BASIC and VERIFIED daily limits. */
@Entity
@Table(
    name = "daily_usage",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_daily_usage_user_date",
            columnNames = {"user_id", "usage_date"}))
public class DailyUsage {

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id", nullable = false, updatable = false)
  private Integer id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private Integer userId;

  @Column(name = "usage_date", nullable = false, updatable = false)
  private LocalDate usageDate;

  @Column(name = "total_bill_amount", nullable = false, precision = 18, scale = 2)
  private BigDecimal totalBillAmount;

  @Column(name = "payment_count", nullable = false)
  private Integer paymentCount;

  @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "datetime2")
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2")
  private Instant updatedAt;

  @Version
  @Column(name = "version")
  private Long version;

  protected DailyUsage() {}

  private DailyUsage(Integer userId, LocalDate usageDate, Instant now) {
    this.userId = userId;
    this.usageDate = usageDate;
    this.totalBillAmount = ZERO;
    this.paymentCount = 0;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public static DailyUsage create(Integer userId, LocalDate usageDate, Instant now) {
    if (userId == null || usageDate == null) {
      throw new IllegalArgumentException("userId and usageDate must not be null");
    }
    return new DailyUsage(userId, usageDate, now);
  }

  public void addHeld(BigDecimal amount, Instant now) {
    BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
    this.totalBillAmount = this.totalBillAmount.add(normalized);
    this.paymentCount = this.paymentCount + 1;
    this.updatedAt = now;
  }

  public void release(BigDecimal amount, Instant now) {
    BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
    this.totalBillAmount = this.totalBillAmount.subtract(normalized).max(ZERO);
    this.paymentCount = Math.max(0, this.paymentCount - 1);
    this.updatedAt = now;
  }

  public Integer getId() {
    return id;
  }

  public Integer getUserId() {
    return userId;
  }

  public LocalDate getUsageDate() {
    return usageDate;
  }

  public BigDecimal getTotalBillAmount() {
    return totalBillAmount;
  }

  public Integer getPaymentCount() {
    return paymentCount;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
