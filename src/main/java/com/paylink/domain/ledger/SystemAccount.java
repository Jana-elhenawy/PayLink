package com.paylink.domain.ledger;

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
@Table(name = "system_accounts")
public class SystemAccount {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "system_account_id", nullable = false)
  private Integer id;

  @Column(name = "account_code", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String accountCode;

  @Column(name = "account_name", nullable = false, length = 100, columnDefinition = "nvarchar(100)")
  private String accountName;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_type", nullable = false, length = 30, columnDefinition = "varchar(30)")
  private SystemAccountType accountType;

  @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
  private String currencyCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private SystemAccountStatus status;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime updatedAt;

  protected SystemAccount() {}

  public static SystemAccount create(
      String accountCode, String accountName, SystemAccountType accountType, LocalDateTime now) {
    SystemAccount account = new SystemAccount();
    account.accountCode = accountCode;
    account.accountName = accountName;
    account.accountType = accountType;
    account.currencyCode = "EGP";
    account.status = SystemAccountStatus.ACTIVE;
    account.createdAt = now;
    account.updatedAt = now;
    return account;
  }

  public Integer getId() {
    return id;
  }

  public String getAccountCode() {
    return accountCode;
  }

  public String getAccountName() {
    return accountName;
  }

  public SystemAccountType getAccountType() {
    return accountType;
  }

  public String getCurrencyCode() {
    return currencyCode;
  }

  public SystemAccountStatus getStatus() {
    return status;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }
}
