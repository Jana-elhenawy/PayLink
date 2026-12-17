package com.paylink.account.service;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.dto.RegisterRequest;
import com.paylink.account.exception.AccountDomainException;
import com.paylink.account.repository.UserAccountRepository;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Account registration (US-01) and verification upgrade (US-02) service. */
@Service
public class AccountService {

  private static final Pattern EGYPT_MOBILE_PATTERN = Pattern.compile("^01[0125][0-9]{8}$");
  private static final int PBKDF2_ITERATIONS = 65_536;
  private static final int PBKDF2_KEY_BITS = 256;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final UserAccountRepository userAccountRepository;
  private final WalletRepository walletRepository;
  private final AuditService auditService;

  public AccountService(
      UserAccountRepository userAccountRepository,
      WalletRepository walletRepository,
      AuditService auditService) {
    this.userAccountRepository = userAccountRepository;
    this.walletRepository = walletRepository;
    this.auditService = auditService;
  }

  @Transactional
  public AccountResponse registerCustomer(RegisterRequest request) {
    validateRegistration(request);
    String normalizedMobile = request.mobileNumber().trim();
    if (userAccountRepository.existsByMobileNumber(normalizedMobile)) {
      throw AccountDomainException.mobileAlreadyRegistered();
    }

    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    String passwordHash = hashPassword(request.password());
    UserAccount account =
        userAccountRepository.save(
            UserAccount.register(
                request.fullName().trim(),
                normalizedMobile,
                passwordHash,
                AccountRole.CUSTOMER,
                now));
    Wallet wallet = walletRepository.save(Wallet.create(account, WalletKind.CUSTOMER, now));

    BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    return AccountResponse.from(account, wallet.getId(), zero, zero);
  }

  @Transactional
  public AccountResponse upgradeToVerified(
      Integer targetUserId, String reason, CurrentUser caller) {
    if (targetUserId == null || targetUserId <= 0) {
      throw AccountDomainException.invalidInput("userId must be positive");
    }
    if (reason == null || reason.isBlank()) {
      throw AccountDomainException.invalidInput("reason is required");
    }

    UserAccount account =
        userAccountRepository
            .findById(targetUserId)
            .orElseThrow(() -> new AccountNotFoundException(targetUserId));
    if (account.getVerificationLevel() == VerificationLevel.VERIFIED) {
      throw AccountDomainException.alreadyVerified(targetUserId);
    }

    String beforeValue = "verificationLevel=" + account.getVerificationLevel();
    account.upgradeToVerified(LocalDateTime.now(ZoneOffset.UTC));
    userAccountRepository.save(account);

    String actorName = caller != null ? caller.role().name() + "#" + caller.userId() : "ADMIN";
    Integer actorId = caller != null ? caller.userId() : null;
    auditService.record(
        RecordAuditCommand.forUser(
            actorId,
            actorName,
            "ACCOUNT_VERIFICATION_UPGRADE",
            "USER_ACCOUNT",
            account.getId().toString(),
            reason.trim(),
            beforeValue,
            "verificationLevel=VERIFIED"));

    Integer walletId =
        walletRepository.findByUserAccountId(targetUserId).map(Wallet::getId).orElse(null);
    return AccountResponse.from(account, walletId, null, null);
  }

  private static void validateRegistration(RegisterRequest request) {
    if (request == null) {
      throw AccountDomainException.invalidInput("Registration payload is required");
    }
    List<String> invalidFields = new ArrayList<>();
    if (request.fullName() == null || request.fullName().isBlank()) {
      invalidFields.add("fullName");
    }
    if (request.mobileNumber() == null
        || !EGYPT_MOBILE_PATTERN.matcher(request.mobileNumber().trim()).matches()) {
      invalidFields.add("mobileNumber");
    }
    if (request.password() == null
        || request.password().isBlank()
        || request.password().length() < 8) {
      invalidFields.add("password");
    }
    if (!invalidFields.isEmpty()) {
      throw AccountDomainException.invalidInput(
          "Invalid or missing fields: " + String.join(", ", invalidFields));
    }
  }

  private static String hashPassword(String rawPassword) {
    byte[] salt = new byte[16];
    SECURE_RANDOM.nextBytes(salt);
    try {
      PBEKeySpec spec =
          new PBEKeySpec(rawPassword.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
      SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
      byte[] hash = factory.generateSecret(spec).getEncoded();
      return "pbkdf2_sha256$"
          + PBKDF2_ITERATIONS
          + "$"
          + Base64.getEncoder().encodeToString(salt)
          + "$"
          + Base64.getEncoder().encodeToString(hash);
    } catch (NoSuchAlgorithmException | InvalidKeySpecException ex) {
      throw new IllegalStateException("Password hashing unavailable", ex);
    }
  }
}
