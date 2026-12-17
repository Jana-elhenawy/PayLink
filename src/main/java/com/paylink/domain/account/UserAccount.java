package com.paylink.domain.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_accounts")
public class UserAccount {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "user_account_id", nullable = false)
  private Integer id;

  @Column(name = "full_name", nullable = false, length = 150, columnDefinition = "nvarchar(150)")
  private String fullName;

  @Column(
      name = "mobile_number",
      nullable = false,
      length = 20,
      unique = true,
      columnDefinition = "varchar(20)")
  private String mobileNumber;

  @Column(
      name = "password_hash",
      nullable = false,
      length = 255,
      columnDefinition = "nvarchar(255)")
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_role", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private AccountRole accountRole;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "verification_level",
      nullable = false,
      length = 20,
      columnDefinition = "varchar(20)")
  private VerificationLevel verificationLevel;

  @Column(name = "is_blocked", nullable = false)
  private boolean blocked;

  @Column(name = "blocked_reason", length = 255, columnDefinition = "nvarchar(255)")
  private String blockedReason;

  @Column(name = "blocked_at", columnDefinition = "datetime2(3)")
  private LocalDateTime blockedAt;

  @Column(name = "blocked_until", columnDefinition = "datetime2(3)")
  private LocalDateTime blockedUntil;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime updatedAt;

  protected UserAccount() {}

  public static UserAccount register(
      String fullName,
      String mobileNumber,
      String passwordHash,
      AccountRole role,
      LocalDateTime now) {
    UserAccount account = new UserAccount();
    account.fullName = fullName;
    account.mobileNumber = mobileNumber;
    account.passwordHash = passwordHash;
    account.accountRole = role;
    account.verificationLevel = VerificationLevel.BASIC;
    account.blocked = false;
    account.createdAt = now;
    account.updatedAt = now;
    return account;
  }

  public void upgradeToVerified(LocalDateTime now) {
    this.verificationLevel = VerificationLevel.VERIFIED;
    this.updatedAt = now;
  }

  public Integer getId() {
    return id;
  }

  public String getFullName() {
    return fullName;
  }

  public String getMobileNumber() {
    return mobileNumber;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public AccountRole getAccountRole() {
    return accountRole;
  }

  public VerificationLevel getVerificationLevel() {
    return verificationLevel;
  }

  public boolean isBlocked() {
    return blocked;
  }

  public String getBlockedReason() {
    return blockedReason;
  }

  public LocalDateTime getBlockedAt() {
    return blockedAt;
  }

  public LocalDateTime getBlockedUntil() {
    return blockedUntil;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }
}
