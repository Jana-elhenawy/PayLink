package com.paylink.domain.wallet;

import com.paylink.domain.account.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "wallets")
public class Wallet {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "wallet_id", nullable = false)
  private Integer id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_account_id", nullable = false, unique = true)
  private UserAccount userAccount;

  @Enumerated(EnumType.STRING)
  @Column(name = "wallet_kind", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private WalletKind walletKind;

  @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
  private String currencyCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20, columnDefinition = "varchar(20)")
  private WalletStatus status;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(3)")
  private LocalDateTime updatedAt;

  protected Wallet() {}

  public static Wallet create(UserAccount userAccount, WalletKind kind, LocalDateTime now) {
    Wallet wallet = new Wallet();
    wallet.userAccount = userAccount;
    wallet.walletKind = kind;
    wallet.currencyCode = "EGP";
    wallet.status = WalletStatus.ACTIVE;
    wallet.createdAt = now;
    wallet.updatedAt = now;
    return wallet;
  }

  public Integer getId() {
    return id;
  }

  public UserAccount getUserAccount() {
    return userAccount;
  }

  public WalletKind getWalletKind() {
    return walletKind;
  }

  public String getCurrencyCode() {
    return currencyCode;
  }

  public WalletStatus getStatus() {
    return status;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }
}
