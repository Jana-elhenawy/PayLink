package com.paylink.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Per-channel notification record tracking delivery status and retry schedule (US-22, US-23). */
@Entity
@Table(name = "notifications")
public class Notification {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "notification_id", nullable = false)
  private Integer id;

  @Column(
      name = "payment_reference",
      nullable = false,
      length = 64,
      columnDefinition = "varchar(64)")
  private String paymentReference;

  @Column(name = "user_id", nullable = false)
  private Integer userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private NotificationChannel channel;

  @Column(name = "template_code", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String templateCode;

  @Column(name = "body", nullable = false, length = 1000, columnDefinition = "nvarchar(1000)")
  private String body;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private NotificationStatus status;

  @Column(name = "attempts", nullable = false)
  private int attempts;

  @Column(name = "next_attempt_at", columnDefinition = "datetime2(3)")
  private Instant nextAttemptAt;

  @Column(name = "last_error", length = 500, columnDefinition = "nvarchar(500)")
  private String lastError;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(3)")
  private Instant createdAt;

  protected Notification() {}

  public Notification(
      String paymentReference,
      Integer userId,
      NotificationChannel channel,
      String templateCode,
      String body,
      Instant now) {
    this.paymentReference = paymentReference;
    this.userId = userId;
    this.channel = channel;
    this.templateCode = templateCode;
    this.body = body;
    this.status = NotificationStatus.PENDING;
    this.attempts = 0;
    this.nextAttemptAt = now;
    this.createdAt = now;
  }

  public void markDelivered() {
    this.attempts += 1;
    this.status = NotificationStatus.DELIVERED;
    this.nextAttemptAt = null;
    this.lastError = null;
  }

  public void recordFailure(String errorMessage, int maxAttempts, Instant nextAttemptAt) {
    this.attempts += 1;
    this.lastError = truncateError(errorMessage);
    if (this.attempts >= maxAttempts) {
      this.status = NotificationStatus.UNDELIVERED;
      this.nextAttemptAt = null;
    } else {
      this.status = NotificationStatus.PENDING;
      this.nextAttemptAt = nextAttemptAt;
    }
  }

  private static String truncateError(String error) {
    if (error == null) {
      return null;
    }
    return error.length() <= 500 ? error : error.substring(0, 500);
  }

  public Integer getId() {
    return id;
  }

  public String getPaymentReference() {
    return paymentReference;
  }

  public Integer getUserId() {
    return userId;
  }

  public NotificationChannel getChannel() {
    return channel;
  }

  public String getTemplateCode() {
    return templateCode;
  }

  public String getBody() {
    return body;
  }

  public NotificationStatus getStatus() {
    return status;
  }

  public int getAttempts() {
    return attempts;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public String getLastError() {
    return lastError;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
