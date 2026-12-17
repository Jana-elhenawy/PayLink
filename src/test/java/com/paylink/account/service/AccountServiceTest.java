package com.paylink.account.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.dto.RegisterRequest;
import com.paylink.account.exception.AccountDomainException;
import com.paylink.account.repository.UserAccountRepository;
import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.wallet.repository.WalletRepository;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccountServiceTest {

  private UserAccountRepository userAccountRepository;
  private WalletRepository walletRepository;
  private AuditService auditService;
  private AccountService accountService;

  @BeforeEach
  void setUp() {
    userAccountRepository = mock(UserAccountRepository.class);
    walletRepository = mock(WalletRepository.class);
    auditService = mock(AuditService.class);
    accountService = new AccountService(userAccountRepository, walletRepository, auditService);
  }

  @Test
  void registerCustomerHashesPasswordAndCreatesWalletWithZeroBalance() throws Exception {
    when(userAccountRepository.existsByMobileNumber("01012345678")).thenReturn(false);
    when(userAccountRepository.save(any()))
        .thenAnswer(
            inv -> {
              UserAccount acc = inv.getArgument(0);
              setField(acc, "id", 1);
              return acc;
            });
    when(walletRepository.save(any()))
        .thenAnswer(
            inv -> {
              Wallet w = inv.getArgument(0);
              setField(w, "id", 10);
              return w;
            });

    AccountResponse response =
        accountService.registerCustomer(
            new RegisterRequest("Ali Hassan", "01012345678", "SecretPass123"));

    assertEquals(1, response.userId());
    assertEquals(10, response.walletId());
    assertEquals(VerificationLevel.BASIC, response.verificationLevel());
    assertEquals(new BigDecimal("0.00"), response.availableBalance());
    assertEquals(new BigDecimal("0.00"), response.heldBalance());

    ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
    verify(userAccountRepository).save(captor.capture());
    assertNotEquals("SecretPass123", captor.getValue().getPasswordHash());
    assertTrue(captor.getValue().getPasswordHash().startsWith("pbkdf2_sha256$"));
  }

  @Test
  void registerCustomerRejectsDuplicateMobileAndInvalidFields() {
    when(userAccountRepository.existsByMobileNumber("01012345678")).thenReturn(true);

    AccountDomainException dup =
        assertThrows(
            AccountDomainException.class,
            () ->
                accountService.registerCustomer(
                    new RegisterRequest("Ali", "01012345678", "SecretPass123")));
    assertEquals("MOBILE_ALREADY_REGISTERED", dup.getCode());
    verifyNoInteractions(walletRepository);

    AccountDomainException invalid =
        assertThrows(
            AccountDomainException.class,
            () -> accountService.registerCustomer(new RegisterRequest("", "12345", "short")));
    assertEquals("INVALID_INPUT", invalid.getCode());
    assertTrue(invalid.getMessage().contains("fullName"));
    assertTrue(invalid.getMessage().contains("mobileNumber"));
    assertTrue(invalid.getMessage().contains("password"));
  }

  @Test
  void upgradeToVerifiedUpdatesLevelRecordsAuditAndRejectsAlreadyVerified() throws Exception {
    UserAccount account =
        UserAccount.register(
            "Ali", "01012345678", "hash", AccountRole.CUSTOMER, LocalDateTime.now());
    setField(account, "id", 5);
    when(userAccountRepository.findById(5)).thenReturn(Optional.of(account));
    when(walletRepository.findByUserAccountId(5))
        .thenReturn(Optional.of(Wallet.create(account, WalletKind.CUSTOMER, LocalDateTime.now())));
    when(auditService.record(any()))
        .thenReturn(
            new AuditLogResponse(
                12,
                ActorType.USER,
                1,
                "ADMIN#1",
                "ACCOUNT_VERIFICATION_UPGRADE",
                "USER_ACCOUNT",
                "5",
                "KYC verified",
                "BASIC",
                "VERIFIED",
                null,
                Instant.now()));

    AccountResponse upgraded =
        accountService.upgradeToVerified(5, "KYC verified", new CurrentUser(1, AccountRole.ADMIN));
    assertEquals(VerificationLevel.VERIFIED, upgraded.verificationLevel());
    verify(auditService).record(any());

    AccountDomainException already =
        assertThrows(
            AccountDomainException.class,
            () ->
                accountService.upgradeToVerified(
                    5, "Again", new CurrentUser(1, AccountRole.ADMIN)));
    assertEquals("ALREADY_VERIFIED", already.getCode());
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    f.set(target, value);
  }
}
