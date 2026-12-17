package com.paylink.admin.service;

import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.admin.exception.InvalidAccountActionException;
import com.paylink.admin.port.VelocityBlockClearPort;
import com.paylink.admin.repository.AdminAccountRepository;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling support-initiated account blocking and unblocking with mandatory audit logging
 * and velocity block clearing (US-21, AC-21.1 to AC-21.6).
 */
@Service
public class AccountBlockService {

  private final AdminAccountRepository accountRepository;
  private final VelocityBlockClearPort velocityBlockClearPort;
  private final AuditService auditService;
  private final Clock clock;

  public AccountBlockService(
      AdminAccountRepository accountRepository,
      VelocityBlockClearPort velocityBlockClearPort,
      AuditService auditService,
      Clock clock) {
    this.accountRepository = accountRepository;
    this.velocityBlockClearPort = velocityBlockClearPort;
    this.auditService = auditService;
    this.clock = clock;
  }

  @Transactional
  public AccountBlockResponse block(Integer userId, String reason, CurrentUser caller) {
    validateCaller(caller);
    String trimmedReason = validateReason(reason);
    UserAccount account = loadAccount(userId);

    if (account.isBlocked()) {
      Instant existingBlockedAt =
          account.getBlockedAt() != null ? account.getBlockedAt().toInstant(ZoneOffset.UTC) : null;
      return new AccountBlockResponse(
          userId,
          true,
          false,
          account.getBlockedReason(),
          existingBlockedAt,
          "Account is already blocked; no changes made");
    }

    Instant now = clock.instant();
    LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
    accountRepository.blockAccount(userId, trimmedReason, nowUtc, nowUtc);

    auditService.record(
        RecordAuditCommand.forUser(
            caller.userId(),
            "support#" + caller.userId(),
            "ACCOUNT_BLOCKED",
            "USER_ACCOUNT",
            String.valueOf(userId),
            trimmedReason,
            "blocked=false",
            "blocked=true"));

    return new AccountBlockResponse(
        userId, true, true, trimmedReason, now, "Account blocked successfully");
  }

  @Transactional
  public AccountBlockResponse unblock(Integer userId, String reason, CurrentUser caller) {
    validateCaller(caller);
    String trimmedReason = validateReason(reason);
    UserAccount account = loadAccount(userId);
    boolean wasBlocked = account.isBlocked();

    Instant now = clock.instant();
    LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
    accountRepository.unblockAccount(userId, nowUtc);
    velocityBlockClearPort.clearActiveVelocityBlock(userId);

    auditService.record(
        RecordAuditCommand.forUser(
            caller.userId(),
            "support#" + caller.userId(),
            "ACCOUNT_UNBLOCKED",
            "USER_ACCOUNT",
            String.valueOf(userId),
            trimmedReason,
            "blocked=" + wasBlocked,
            "blocked=false"));

    return new AccountBlockResponse(
        userId, false, wasBlocked, trimmedReason, null, "Account unblocked successfully");
  }

  private UserAccount loadAccount(Integer userId) {
    if (userId == null || userId <= 0) {
      throw new InvalidAccountActionException("userId must be positive");
    }
    return accountRepository
        .findById(userId)
        .orElseThrow(() -> new AccountNotFoundException(userId));
  }

  private static void validateCaller(CurrentUser caller) {
    if (caller == null) {
      throw new InvalidAccountActionException("caller is required");
    }
  }

  private static String validateReason(String reason) {
    if (reason == null || reason.isBlank()) {
      throw new InvalidAccountActionException("reason is required");
    }
    String trimmed = reason.trim();
    if (trimmed.length() > 255) {
      throw new InvalidAccountActionException("reason must not exceed 255 characters");
    }
    return trimmed;
  }
}
