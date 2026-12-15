package com.paylink.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.account.config.AccountPortConfiguration;
import com.paylink.account.model.AccountProfile;
import com.paylink.account.model.AccountTier;
import com.paylink.account.port.AccountProfilePort;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.admin.exception.InvalidAccountActionException;
import com.paylink.admin.repository.AdminAccountRepository;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DatabaseAccountProfilePortTest {

  private final AdminAccountRepository accountRepository = mock(AdminAccountRepository.class);
  private final DatabaseAccountProfilePort port = new DatabaseAccountProfilePort(accountRepository);

  @Test
  void returnsActiveBasicProfile() {
    UserAccount account = mock(UserAccount.class);
    when(account.isBlocked()).thenReturn(false);
    when(account.getBlockedUntil()).thenReturn(null);
    when(account.getVerificationLevel()).thenReturn(VerificationLevel.BASIC);
    when(accountRepository.findById(10)).thenReturn(Optional.of(account));

    AccountProfile profile = port.getProfile(10);

    assertFalse(profile.blocked());
    assertNull(profile.blockedUntil());
    assertEquals(AccountTier.BASIC, profile.tier());
  }

  @Test
  void returnsBlockedVerifiedProfileWithUtcBlockedUntil() {
    LocalDateTime until = LocalDateTime.of(2026, 12, 15, 14, 30, 0);
    UserAccount account = mock(UserAccount.class);
    when(account.isBlocked()).thenReturn(true);
    when(account.getBlockedUntil()).thenReturn(until);
    when(account.getVerificationLevel()).thenReturn(VerificationLevel.VERIFIED);
    when(accountRepository.findById(11)).thenReturn(Optional.of(account));

    AccountProfile profile = port.getProfile(11);

    assertTrue(profile.blocked());
    assertEquals(until.toInstant(ZoneOffset.UTC), profile.blockedUntil());
    assertEquals(AccountTier.VERIFIED, profile.tier());
  }

  @Test
  void throwsWhenAccountMissingOrIdInvalid() {
    when(accountRepository.findById(99)).thenReturn(Optional.empty());
    assertThrows(AccountNotFoundException.class, () -> port.getProfile(99));
    assertThrows(InvalidAccountActionException.class, () -> port.getProfile(0));
    assertThrows(InvalidAccountActionException.class, () -> port.getProfile(null));
  }

  @Test
  void databaseAccountProfilePortOverridesFallbackInAccountPortConfiguration() {
    new ApplicationContextRunner()
        .withUserConfiguration(AccountPortConfiguration.class)
        .withBean(AdminAccountRepository.class, () -> mock(AdminAccountRepository.class))
        .withBean(DatabaseAccountProfilePort.class)
        .run(
            context -> {
              AccountProfilePort resolved = context.getBean(AccountProfilePort.class);
              assertInstanceOf(DatabaseAccountProfilePort.class, resolved);
            });
  }
}
