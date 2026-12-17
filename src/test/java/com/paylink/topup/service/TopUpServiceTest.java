package com.paylink.topup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.account.repository.UserAccountRepository;
import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.AccessDeniedException;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.ledger.service.LedgerService;
import com.paylink.topup.dto.AgentCashTopUpRequest;
import com.paylink.topup.dto.CardTopUpRequest;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.topup.exception.CardDeclinedException;
import com.paylink.topup.model.TopUpMethod;
import com.paylink.topup.model.TopUpStatus;
import com.paylink.topup.model.WalletTopUp;
import com.paylink.topup.port.SimulatedCardGatewayPort;
import com.paylink.topup.port.StubSimulatedCardGatewayAdapter;
import com.paylink.topup.repository.WalletTopUpRepository;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.IdempotencyException;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.repository.WalletRepository;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopUpServiceTest {

  private WalletRepository walletRepository;
  private UserAccountRepository userAccountRepository;
  private WalletTopUpRepository walletTopUpRepository;
  private SimulatedCardGatewayPort cardGatewayPort;
  private LedgerService ledgerService;
  private AuditService auditService;
  private TopUpService topUpService;

  private UserAccount customer;
  private Wallet customerWallet;
  private UserAccount agent;
  private Wallet agentWallet;

  @BeforeEach
  void setUp() throws Exception {
    walletRepository = mock(WalletRepository.class);
    userAccountRepository = mock(UserAccountRepository.class);
    walletTopUpRepository = mock(WalletTopUpRepository.class);
    cardGatewayPort = new StubSimulatedCardGatewayAdapter();
    ledgerService = mock(LedgerService.class);
    auditService = mock(AuditService.class);
    topUpService =
        new TopUpService(
            walletRepository,
            userAccountRepository,
            walletTopUpRepository,
            cardGatewayPort,
            ledgerService,
            auditService);

    LocalDateTime now = LocalDateTime.of(2026, 12, 17, 12, 0);
    customer = UserAccount.register("Cust", "01012345678", "hash", AccountRole.CUSTOMER, now);
    setField(customer, "id", 1);
    customerWallet = Wallet.create(customer, WalletKind.CUSTOMER, now);
    setField(customerWallet, "id", 10);

    agent = UserAccount.register("Agent", "01099998888", "hash", AccountRole.AGENT, now);
    setField(agent, "id", 2);
    agentWallet = Wallet.create(agent, WalletKind.AGENT, now);
    setField(agentWallet, "id", 20);

    when(userAccountRepository.findById(1)).thenReturn(Optional.of(customer));
    when(userAccountRepository.findById(2)).thenReturn(Optional.of(agent));
    when(auditService.record(any()))
        .thenReturn(
            new AuditLogResponse(
                88,
                ActorType.USER,
                1,
                "CUSTOMER#1",
                "TOP_UP",
                "WALLET",
                "10",
                "Top up",
                null,
                null,
                UUID.randomUUID(),
                Instant.now()));
  }

  @Test
  void cardTopUpDeclinedWritesNoLedgerEntryAndThrowsCardDeclined() {
    CurrentUser caller = new CurrentUser(1, AccountRole.CUSTOMER);
    when(walletRepository.findByUserAccountId(1)).thenReturn(Optional.of(customerWallet));
    when(walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(1, "key-1"))
        .thenReturn(Optional.empty());
    when(walletTopUpRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    assertThrows(
        CardDeclinedException.class,
        () ->
            topUpService.topUpByCard(
                caller,
                new CardTopUpRequest(new BigDecimal("100.00"), "tok_decline", null),
                "key-1"));

    verifyNoInteractions(ledgerService);
  }

  @Test
  void cardTopUpIdempotencyReplaysStoredResultAndRejectsMismatch() throws Exception {
    CurrentUser caller = new CurrentUser(1, AccountRole.CUSTOMER);
    when(walletRepository.findByUserAccountId(1)).thenReturn(Optional.of(customerWallet));
    when(walletRepository.findByUserAccountIdForUpdate(1)).thenReturn(Optional.of(customerWallet));
    when(ledgerService.getBalances(customerWallet))
        .thenReturn(
            new WalletBalanceResponse(10, "EGP", new BigDecimal("500.00"), BigDecimal.ZERO));

    when(walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(1, "key-2"))
        .thenReturn(Optional.empty());
    when(walletTopUpRepository.save(any()))
        .thenAnswer(
            inv -> {
              WalletTopUp t = inv.getArgument(0);
              setField(t, "id", 301);
              return t;
            });

    TopUpResponse first =
        topUpService.topUpByCard(
            caller, new CardTopUpRequest(new BigDecimal("500.00"), "tok_ok", null), "key-2");
    assertEquals(TopUpStatus.APPROVED, first.status());
    assertEquals(TopUpMethod.CARD, first.method());

    WalletTopUp stored =
        WalletTopUp.approved(
            customerWallet,
            customer,
            TopUpMethod.CARD,
            new BigDecimal("500.00"),
            "key-2",
            sha256("CARD:10:500.00"),
            first.operationId(),
            88,
            LocalDateTime.now());
    setField(stored, "id", 301);
    when(walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(1, "key-2"))
        .thenReturn(Optional.of(stored));

    TopUpResponse replay =
        topUpService.topUpByCard(
            caller, new CardTopUpRequest(new BigDecimal("500.00"), "tok_ok", null), "key-2");
    assertEquals(first.topUpId(), replay.topUpId());
    verify(ledgerService, times(1)).postCardTopUp(any(), any(), any(), any(), any(), any());

    assertThrows(
        IdempotencyException.class,
        () ->
            topUpService.topUpByCard(
                caller, new CardTopUpRequest(new BigDecimal("200.00"), "tok_ok", null), "key-2"));
  }

  @Test
  void cardTopUpForAnotherWalletIsDenied() {
    CurrentUser caller = new CurrentUser(1, AccountRole.CUSTOMER);
    when(walletRepository.findByUserAccountId(1)).thenReturn(Optional.of(customerWallet));

    assertThrows(
        AccessDeniedException.class,
        () ->
            topUpService.topUpByCard(
                caller, new CardTopUpRequest(new BigDecimal("100.00"), "tok_ok", 999), "key-3"));
  }

  @Test
  void agentCashTopUpRejectsWhenAgentBalanceInsufficient() {
    CurrentUser agentCaller = new CurrentUser(2, AccountRole.AGENT);
    when(walletTopUpRepository.findByInitiatedByIdAndIdempotencyKey(2, "cash-1"))
        .thenReturn(Optional.empty());
    when(walletRepository.findByUserAccountId(2)).thenReturn(Optional.of(agentWallet));
    when(walletRepository.findByUserAccountId(1)).thenReturn(Optional.of(customerWallet));
    when(walletRepository.findByIdForUpdate(10)).thenReturn(Optional.of(customerWallet));
    when(walletRepository.findByIdForUpdate(20)).thenReturn(Optional.of(agentWallet));
    when(ledgerService.getBalances(agentWallet))
        .thenReturn(
            new WalletBalanceResponse(20, "EGP", new BigDecimal("100.00"), BigDecimal.ZERO));

    InsufficientFundsException ex =
        assertThrows(
            InsufficientFundsException.class,
            () ->
                topUpService.cashTopUpForCustomer(
                    agentCaller, new AgentCashTopUpRequest(1, new BigDecimal("500.00")), "cash-1"));
    assertEquals("INSUFFICIENT_AGENT_FUNDS", ex.getCode());
  }

  private static String sha256(String input) throws Exception {
    byte[] digest =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    return java.util.HexFormat.of().formatHex(digest);
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field f = target.getClass().getDeclaredField(fieldName);
    f.setAccessible(true);
    f.set(target, value);
  }
}
