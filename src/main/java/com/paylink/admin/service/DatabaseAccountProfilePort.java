package com.paylink.admin.service;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.model.AccountTier;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.admin.exception.InvalidAccountActionException;
import com.paylink.admin.repository.AdminAccountRepository;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed implementation of {@link AccountProfilePort} reading from {@code
 * dbo.user_accounts}. Replaces the fallback stub in {@code AccountPortConfiguration}.
 */
@Service
public class DatabaseAccountProfilePort implements AccountProfilePort {

  private final AdminAccountRepository accountRepository;

  public DatabaseAccountProfilePort(AdminAccountRepository accountRepository) {
    this.accountRepository = accountRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public AccountProfile getProfile(Integer userId) {
    if (userId == null || userId <= 0) {
      throw new InvalidAccountActionException("userId must be positive");
    }
    UserAccount account =
        accountRepository.findById(userId).orElseThrow(() -> new AccountNotFoundException(userId));

    AccountTier tier =
        account.getVerificationLevel() == VerificationLevel.VERIFIED
            ? AccountTier.VERIFIED
            : AccountTier.BASIC;
    Instant blockedUntil =
        account.getBlockedUntil() != null
            ? account.getBlockedUntil().toInstant(ZoneOffset.UTC)
            : null;
    return new AccountProfile(account.isBlocked(), blockedUntil, tier);
  }
}
