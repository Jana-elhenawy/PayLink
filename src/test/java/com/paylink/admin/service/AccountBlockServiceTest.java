package com.paylink.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.admin.exception.InvalidAccountActionException;
import com.paylink.admin.port.NoOpVelocityBlockClearAdapter;
import com.paylink.admin.port.VelocityBlockClearPort;
import com.paylink.admin.repository.AdminAccountRepository;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccountBlockServiceTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-15T12:00:00Z");
  private static final CurrentUser SUPPORT_USER = new CurrentUser(30, AccountRole.SUPPORT);

  private AdminAccountRepository accountRepository;
  private VelocityBlockClearPort velocityBlockClearPort;
  private AuditService auditService;
  private AccountBlockService service;

  @BeforeEach
  void setUp() {
    accountRepository = mock(AdminAccountRepository.class);
    velocityBlockClearPort = mock(VelocityBlockClearPort.class);
    auditService = mock(AuditService.class);
    service =
        new AccountBlockService(
            accountRepository,
            velocityBlockClearPort,
            auditService,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void blockUpdatesAccountAndWritesAuditRecord() {
    UserAccount account = mock(UserAccount.class);
    when(account.isBlocked()).thenReturn(false);
    when(accountRepository.findById(42)).thenReturn(Optional.of(account));

    AccountBlockResponse response = service.block(42, "Suspicious rapid payments", SUPPORT_USER);

    assertTrue(response.blocked());
    assertTrue(response.changed());
    assertEquals(FIXED_NOW, response.blockedAt());

    LocalDateTime expectedUtc = LocalDateTime.ofInstant(FIXED_NOW, ZoneOffset.UTC);
    verify(accountRepository)
        .blockAccount(42, "Suspicious rapid payments", expectedUtc, expectedUtc);

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals(ActorType.USER, cmd.actorType());
    assertEquals(30, cmd.actorId());
    assertEquals("ACCOUNT_BLOCKED", cmd.action());
    assertEquals("USER_ACCOUNT", cmd.entityType());
    assertEquals("42", cmd.entityId());
    assertEquals("Suspicious rapid payments", cmd.reason());
    assertEquals("blocked=false", cmd.beforeValue());
    assertEquals("blocked=true", cmd.afterValue());
  }

  @Test
  void repeatBlockMakesNoChangeAndWritesNoAudit() {
    LocalDateTime blockedAt = LocalDateTime.of(2026, 12, 15, 9, 0, 0);
    UserAccount account = mock(UserAccount.class);
    when(account.isBlocked()).thenReturn(true);
    when(account.getBlockedReason()).thenReturn("Earlier fraud report");
    when(account.getBlockedAt()).thenReturn(blockedAt);
    when(accountRepository.findById(42)).thenReturn(Optional.of(account));

    AccountBlockResponse response = service.block(42, "Second block attempt", SUPPORT_USER);

    assertTrue(response.blocked());
    assertFalse(response.changed());
    assertEquals("Earlier fraud report", response.reason());
    verify(accountRepository, never()).blockAccount(any(), any(), any(), any());
    verifyNoInteractions(auditService);
  }

  @Test
  void unblockClearsBlockAndVelocityBlockAndWritesAuditRecord() {
    UserAccount account = mock(UserAccount.class);
    when(account.isBlocked()).thenReturn(true);
    when(accountRepository.findById(42)).thenReturn(Optional.of(account));

    AccountBlockResponse response = service.unblock(42, "Verified customer identity", SUPPORT_USER);

    assertFalse(response.blocked());
    assertTrue(response.changed());
    assertNull(response.blockedAt());

    verify(accountRepository).unblockAccount(eq(42), any(LocalDateTime.class));
    verify(velocityBlockClearPort).clearActiveVelocityBlock(42);

    ArgumentCaptor<RecordAuditCommand> captor = ArgumentCaptor.forClass(RecordAuditCommand.class);
    verify(auditService).record(captor.capture());
    RecordAuditCommand cmd = captor.getValue();
    assertEquals("ACCOUNT_UNBLOCKED", cmd.action());
    assertEquals("Verified customer identity", cmd.reason());
    assertEquals("blocked=true", cmd.beforeValue());
    assertEquals("blocked=false", cmd.afterValue());
  }

  @Test
  void missingReasonOrMissingAccountIsRejected() {
    assertThrows(InvalidAccountActionException.class, () -> service.block(42, "  ", SUPPORT_USER));
    assertThrows(
        InvalidAccountActionException.class, () -> service.unblock(42, null, SUPPORT_USER));
    verifyNoInteractions(accountRepository, auditService);

    when(accountRepository.findById(999)).thenReturn(Optional.empty());
    assertThrows(
        AccountNotFoundException.class, () -> service.block(999, "Valid reason", SUPPORT_USER));
  }

  @Test
  void oversizedReasonOrMissingCallerIsRejected() {
    String tooLong = "x".repeat(256);
    assertThrows(
        InvalidAccountActionException.class, () -> service.block(42, tooLong, SUPPORT_USER));
    assertThrows(
        InvalidAccountActionException.class, () -> service.block(42, "Valid reason", null));
    assertThrows(
        InvalidAccountActionException.class, () -> service.unblock(42, "Valid reason", null));
    verifyNoInteractions(accountRepository, auditService);
  }

  @Test
  void noOpVelocityBlockAdapterExecutesSafely() {
    new NoOpVelocityBlockClearAdapter().clearActiveVelocityBlock(42);
  }
}
