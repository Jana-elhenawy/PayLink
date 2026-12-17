package com.paylink.topup.service;

import com.paylink.account.repository.UserAccountRepository;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.AccessDeniedException;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletStatus;
import com.paylink.ledger.service.LedgerService;
import com.paylink.topup.dto.AgentCashTopUpRequest;
import com.paylink.topup.dto.CardTopUpRequest;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.topup.exception.CardDeclinedException;
import com.paylink.topup.model.TopUpMethod;
import com.paylink.topup.model.TopUpStatus;
import com.paylink.topup.model.WalletTopUp;
import com.paylink.topup.port.SimulatedCardGatewayPort;
import com.paylink.topup.repository.WalletTopUpRepository;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.IdempotencyException;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidAmountException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.exception.WalletNotFoundException;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Wallet top-up service for simulated card (AC-04.1, AC-04.2, AC-04.9) and agent cash (AC-04.3,
 * AC-04.4) flows with idempotency (AC-04.6) and atomic audit/ledger recording (AC-25.8).
 *
 * <p>Card gateway authorization runs outside any wallet database lock so network latency never
 * blocks concurrent wallet operations.
 */
@Service
public class TopUpService {

  private final WalletRepository walletRepository;
  private final UserAccountRepository userAccountRepository;
  private final WalletTopUpRepository walletTopUpRepository;
  private final SimulatedCardGatewayPort cardGatewayPort;
  private final LedgerService ledgerService;
  private final AuditService auditService;
  private final TransactionOperations transactionOperations;

  @Autowired
  public TopUpService(
      WalletRepository walletRepository,
      UserAccountRepository userAccountRepository,
      WalletTopUpRepository walletTopUpRepository,
      SimulatedCardGatewayPort cardGatewayPort,
      LedgerService ledgerService,
      AuditService auditService,
      ObjectProvider<PlatformTransactionManager> transactionManagerProvider) {
    this(
        walletRepository,
        userAccountRepository,
        walletTopUpRepository,
        cardGatewayPort,
        ledgerService,
        auditService,
        resolveTxOps(transactionManagerProvider));
  }

  public TopUpService(
      WalletRepository walletRepository,
      UserAccountRepository userAccountRepository,
      WalletTopUpRepository walletTopUpRepository,
      SimulatedCardGatewayPort cardGatewayPort,
      LedgerService ledgerService,
      AuditService auditService) {
    this(
        walletRepository,
        userAccountRepository,
        walletTopUpRepository,
        cardGatewayPort,
        ledgerService,
        auditService,
        TransactionOperations.withoutTransaction());
  }

  private TopUpService(
      WalletRepository walletRepository,
      UserAccountRepository userAccountRepository,
      WalletTopUpRepository walletTopUpRepository,
      SimulatedCardGatewayPort cardGatewayPort,
      LedgerService ledgerService,
      AuditService auditService,
      TransactionOperations transactionOperations) {
    this.walletRepository = walletRepository;
    this.userAccountRepository = userAccountRepository;
    this.walletTopUpRepository = walletTopUpRepository;
    this.cardGatewayPort = cardGatewayPort;
    this.ledgerService = ledgerService;
    this.auditService = auditService;
    this.transactionOperations = transactionOperations;
  }

  private static TransactionOperations resolveTxOps(
      ObjectProvider<PlatformTransactionManager> provider) {
    PlatformTransactionManager txManager = provider != null ? provider.getIfAvailable() : null;
    return txManager != null
        ? new TransactionTemplate(txManager)
        : TransactionOperations.withoutTransaction();
  }

  public TopUpResponse topUpByCard(
      CurrentUser caller, CardTopUpRequest request, String idempotencyKey) {
    String normalizedKey = requireIdempotencyKey(idempotencyKey);
    if (request == null) {
      throw new InvalidAmountException("Top-up request payload is required");
    }
    BigDecimal amount = LedgerService.normalizePositiveAmount(request.amount(), "amount");

    Wallet initialWallet =
        walletRepository
            .findByUserAccountId(caller.userId())
            .orElseThrow(
                () -> new WalletNotFoundException("Wallet not found for user " + caller.userId()));

    if (request.targetWalletId() != null
        && !request.targetWalletId().equals(initialWallet.getId())) {
      throw new AccessDeniedException("Cannot top up another user's wallet by card");
    }
    if (initialWallet.getStatus() != WalletStatus.ACTIVE) {
      throw new InvalidHoldStateException("Wallet is not ACTIVE: " + initialWallet.getStatus());
    }

    String requestHash = sha256("CARD:" + initialWallet.getId() + ":" + amount);
    Optional<WalletTopUp> preCheck =
        walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(caller.userId(), normalizedKey);
    if (preCheck.isPresent()) {
      return handleExistingTopUp(preCheck.get(), requestHash);
    }

    // External card gateway call executes BEFORE acquiring any wallet pessimistic lock.
    boolean approved = cardGatewayPort.authorize(request.cardToken(), amount);
    if (!approved) {
      transactionOperations.executeWithoutResult(
          status -> {
            Optional<WalletTopUp> raceCheck =
                walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(
                    caller.userId(), normalizedKey);
            if (raceCheck.isPresent()) {
              handleExistingTopUp(raceCheck.get(), requestHash);
              return;
            }
            UserAccount actor =
                userAccountRepository
                    .findById(caller.userId())
                    .orElseThrow(() -> new AccountNotFoundException(caller.userId()));
            walletTopUpRepository.save(
                WalletTopUp.declined(
                    initialWallet,
                    actor,
                    TopUpMethod.CARD,
                    amount,
                    normalizedKey,
                    requestHash,
                    "CARD_DECLINED",
                    LocalDateTime.now(ZoneOffset.UTC)));
          });
      throw new CardDeclinedException();
    }

    return transactionOperations.execute(
        status -> {
          Wallet lockedWallet =
              walletRepository
                  .findByUserAccountIdForUpdate(caller.userId())
                  .orElseThrow(
                      () ->
                          new WalletNotFoundException(
                              "Wallet not found for user " + caller.userId()));

          Optional<WalletTopUp> existing =
              walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(
                  caller.userId(), normalizedKey);
          if (existing.isPresent()) {
            return handleExistingTopUp(existing.get(), requestHash);
          }

          UserAccount actor =
              userAccountRepository
                  .findById(caller.userId())
                  .orElseThrow(() -> new AccountNotFoundException(caller.userId()));
          LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

          WalletBalanceResponse beforeBalances = ledgerService.getBalances(lockedWallet);
          UUID operationId = UUID.randomUUID();
          String actorName = caller.role().name() + "#" + caller.userId();

          AuditLogResponse audit =
              auditService.record(
                  new RecordAuditCommand(
                      ActorType.USER,
                      caller.userId(),
                      actorName,
                      "WALLET_CARD_TOP_UP",
                      "WALLET",
                      lockedWallet.getId().toString(),
                      "Simulated card top-up of " + amount + " EGP",
                      "available=" + beforeBalances.availableBalance(),
                      "available=" + beforeBalances.availableBalance().add(amount),
                      operationId));

          WalletTopUp savedTopUp =
              walletTopUpRepository.save(
                  WalletTopUp.approved(
                      lockedWallet,
                      actor,
                      TopUpMethod.CARD,
                      amount,
                      normalizedKey,
                      requestHash,
                      operationId,
                      audit.id(),
                      now));

          ledgerService.postCardTopUp(
              lockedWallet, amount, operationId, audit.id(), savedTopUp.getId(), "Card top-up");

          return TopUpResponse.from(savedTopUp, beforeBalances.availableBalance().add(amount));
        });
  }

  @Transactional
  public TopUpResponse cashTopUpForCustomer(
      CurrentUser caller, AgentCashTopUpRequest request, String idempotencyKey) {
    String normalizedKey = requireIdempotencyKey(idempotencyKey);
    if (request == null || request.customerUserId() == null || request.customerUserId() <= 0) {
      throw new InvalidAmountException("customerUserId must be positive");
    }
    if (request.customerUserId().equals(caller.userId())) {
      throw new AccessDeniedException("Agent cannot perform cash top-up on own account");
    }
    BigDecimal amount = LedgerService.normalizePositiveAmount(request.amount(), "amount");

    String requestHash = sha256("AGENT_CASH:" + request.customerUserId() + ":" + amount);
    Optional<WalletTopUp> existing =
        walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(caller.userId(), normalizedKey);
    if (existing.isPresent()) {
      return handleExistingTopUp(existing.get(), requestHash);
    }

    Wallet agentLookup =
        walletRepository
            .findByUserAccountId(caller.userId())
            .orElseThrow(
                () -> new WalletNotFoundException("Agent wallet not found for " + caller.userId()));
    Wallet customerLookup =
        walletRepository
            .findByUserAccountId(request.customerUserId())
            .orElseThrow(
                () ->
                    new WalletNotFoundException(
                        "Customer wallet not found for " + request.customerUserId()));

    // Lock both wallets in ascending walletId order to prevent deadlocks under concurrency.
    Integer firstId = Math.min(agentLookup.getId(), customerLookup.getId());
    Integer secondId = Math.max(agentLookup.getId(), customerLookup.getId());
    Wallet firstLocked =
        walletRepository
            .findByIdForUpdate(firstId)
            .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + firstId));
    Wallet secondLocked =
        firstId.equals(secondId)
            ? firstLocked
            : walletRepository
                .findByIdForUpdate(secondId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + secondId));

    Wallet agentWallet =
        firstLocked.getId().equals(agentLookup.getId()) ? firstLocked : secondLocked;
    Wallet customerWallet =
        firstLocked.getId().equals(customerLookup.getId()) ? firstLocked : secondLocked;

    if (customerWallet.getUserAccount().getAccountRole() != AccountRole.CUSTOMER) {
      throw new AccessDeniedException("Cash top-up target must be a CUSTOMER account");
    }
    if (agentWallet.getStatus() != WalletStatus.ACTIVE
        || customerWallet.getStatus() != WalletStatus.ACTIVE) {
      throw new InvalidHoldStateException("Both agent and customer wallets must be ACTIVE");
    }

    WalletBalanceResponse agentBalances = ledgerService.getBalances(agentWallet);
    if (agentBalances.availableBalance().compareTo(amount) < 0) {
      throw InsufficientFundsException.agent();
    }
    WalletBalanceResponse customerBalances = ledgerService.getBalances(customerWallet);

    UserAccount agentAccount =
        userAccountRepository
            .findById(caller.userId())
            .orElseThrow(() -> new AccountNotFoundException(caller.userId()));

    UUID operationId = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    String actorName = "AGENT#" + caller.userId();

    AuditLogResponse audit =
        auditService.record(
            new RecordAuditCommand(
                ActorType.USER,
                caller.userId(),
                actorName,
                "AGENT_CASH_TOP_UP",
                "WALLET",
                customerWallet.getId().toString(),
                "Agent " + caller.userId() + " cash top-up of " + amount + " EGP",
                "customerAvailable="
                    + customerBalances.availableBalance()
                    + ",agentAvailable="
                    + agentBalances.availableBalance(),
                "customerAvailable="
                    + customerBalances.availableBalance().add(amount)
                    + ",agentAvailable="
                    + agentBalances.availableBalance().subtract(amount),
                operationId));

    WalletTopUp savedTopUp =
        walletTopUpRepository.save(
            WalletTopUp.approved(
                customerWallet,
                agentAccount,
                TopUpMethod.AGENT_CASH,
                amount,
                normalizedKey,
                requestHash,
                operationId,
                audit.id(),
                now));

    ledgerService.postAgentCashTopUp(
        customerWallet,
        agentWallet,
        amount,
        operationId,
        audit.id(),
        savedTopUp.getId(),
        "Agent cash top-up by agent " + caller.userId());

    return TopUpResponse.from(savedTopUp, customerBalances.availableBalance().add(amount));
  }

  private TopUpResponse handleExistingTopUp(WalletTopUp existing, String requestHash) {
    if (!existing.getRequestHash().equals(requestHash)) {
      throw IdempotencyException.payloadMismatch();
    }
    if (existing.getStatus() == TopUpStatus.DECLINED) {
      throw new CardDeclinedException();
    }
    BigDecimal currentAvailable =
        ledgerService.getBalances(existing.getWallet()).availableBalance();
    return TopUpResponse.from(existing, currentAvailable);
  }

  private static String requireIdempotencyKey(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw IdempotencyException.keyRequired();
    }
    return idempotencyKey.trim();
  }

  private static String sha256(String input) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }
}
