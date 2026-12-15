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

/** Recorded delivery attempt for a {@link Notification} (AC-23.1). */
@Entity
@Table(name = "notification_attempts")
public class NotificationAttempt {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "notification_attempt_id", nullable = false)
  private Integer id;

  @Column(name = "notification_id", nullable = false)
  private Integer notificationId;

  @Column(name = "attempt_number", nullable = false)
  private int attemptNumber;

  @Column(name = "attempted_at", nullable = false, columnDefinition = "datetime2(3)")
  private Instant attemptedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "result", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private NotificationAttemptResult result;

  @Column(name = "error_message", length = 500, columnDefinition = "nvarchar(500)")
  private String errorMessage;

  protected NotificationAttempt() {}

  public NotificationAttempt(
      Integer notificationId,
      int attemptNumber,
      Instant attemptedAt,
      NotificationAttemptResult result,
      String errorMessage) {
    this.notificationId = notificationId;
    this.attemptNumber = attemptNumber;
    this.attemptedAt = attemptedAt;
    this.result = result;
    this.errorMessage = truncate(errorMessage);
  }

  private static String truncate(String msg) {
    if (msg == null) {
      return null;
    }
    return msg.length() <= 500 ? msg : msg.substring(0, 500);
  }

  public Integer getId() {
    return id;
  }

  public Integer getNotificationId() {
    return notificationId;
  }

  public int getAttemptNumber() {
    return attemptNumber;
  }

  public Instant getAttemptedAt() {
    return attemptedAt;
  }

  public NotificationAttemptResult getResult() {
    return result;
  }

  public String getErrorMessage() {
    return errorMessage;
  }
}
