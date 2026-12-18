package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.dto.RegisterRequest;
import com.paylink.account.repository.UserAccountRepository;
import com.paylink.account.service.AccountService;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.topup.dto.AgentCashTopUpRequest;
import com.paylink.topup.dto.CardTopUpRequest;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.topup.service.TopUpService;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.IdempotencyException;
import com.paylink.wallet.exception.InsufficientFundsException;
import com.paylink.wallet.exception.InvalidHoldStateException;
import com.paylink.wallet.port.WalletOperationsPort;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * SQL Server Testcontainers integration test for HC-4 concurrency, idempotent WalletOperationsPort
 * retries, ledger immutability (TR_ledger_entries_immutable), agent cash top-up atomicity, and
 * audit/ledger consistency (AC-25.5 to AC-25.9).
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class WalletConcurrencyIntegrationTest {

  @Container
  static final MSSQLServerContainer<?> SQL_SERVER =
      new MSSQLServerContainer<>("mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) throws Exception {
    try (Connection connection =
            DriverManager.getConnection(
                SQL_SERVER.getJdbcUrl() + ";encrypt=true;trustServerCertificate=true",
                SQL_SERVER.getUsername(),
                SQL_SERVER.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute("IF DB_ID(N'PayLink') IS NULL CREATE DATABASE [PayLink];");
    }
    registry.add(
        "spring.datasource.url",
        () ->
            SQL_SERVER.getJdbcUrl()
                + ";databaseName=PayLink;encrypt=true;trustServerCertificate=true");
    registry.add("spring.datasource.username", SQL_SERVER::getUsername);
    registry.add("spring.datasource.password", SQL_SERVER::getPassword);
    registry.add(
        "spring.datasource.driver-class-name",
        () -> "com.microsoft.sqlserver.jdbc.SQLServerDriver");
    registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    registry.add("spring.flyway.enabled", () -> "true");
  }

  @Autowired private AccountService accountService;
  @Autowired private TopUpService topUpService;
  @Autowired private WalletOperationsPort walletOperationsPort;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private WalletRepository walletRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void hc4ConcurrentHoldsAllowExactlyOneAndPreventNegativeBalance() throws Exception {
    AccountResponse account =
        accountService.registerCustomer(
            new RegisterRequest("HC4 User", "01055551234", "StrongPass123"));
    topUpService.topUpByCard(
        new CurrentUser(account.userId(), AccountRole.CUSTOMER),
        new CardTopUpRequest(new BigDecimal("400.00"), "tok_ok", null),
        "hc4-topup");

    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (int run = 0; run < 20; run++) {
        String refA = "HC4-A-" + run;
        String refB = "HC4-B-" + run;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> taskA = () -> attemptHold(account.userId(), refA, ready, start);
        Callable<Boolean> taskB = () -> attemptHold(account.userId(), refB, ready, start);

        Future<Boolean> fa = pool.submit(taskA);
        Future<Boolean> fb = pool.submit(taskB);
        ready.await();
        start.countDown();

        boolean a = fa.get();
        boolean b = fb.get();
        assertTrue(a ^ b, "Exactly one concurrent hold must succeed in run " + run);

        WalletBalanceResponse balances = walletOperationsPort.getBalancesByUserId(account.userId());
        assertTrue(balances.availableBalance().compareTo(BigDecimal.ZERO) >= 0);

        walletOperationsPort.releaseHold(
            UUID.randomUUID(), a ? refA : refB, "Reset for next HC-4 run");
      }
    } finally {
      pool.shutdownNow();
    }

    // Verify DB-level ledger immutability trigger (AC-05.3).
    assertThrows(
        DataAccessException.class,
        () -> jdbcTemplate.update("UPDATE dbo.ledger_entries SET amount = 1.00"));
    assertThrows(
        DataAccessException.class, () -> jdbcTemplate.update("DELETE FROM dbo.ledger_entries"));

    // Verify zero orphan ledger entries without an audit log (AC-25.7).
    Integer orphanCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.ledger_entries l LEFT JOIN dbo.audit_logs a ON l.audit_record_id = a.audit_log_id WHERE a.audit_log_id IS NULL",
            Integer.class);
    assertEquals(0, orphanCount);
  }

  @Test
  void walletOperationsSupportIdempotentRetriesAndEnforceHoldStateRules() {
    AccountResponse customer =
        accountService.registerCustomer(
            new RegisterRequest("Idem Cust", "01066661234", "StrongPass123"));
    topUpService.topUpByCard(
        new CurrentUser(customer.userId(), AccountRole.CUSTOMER),
        new CardTopUpRequest(new BigDecimal("1000.00"), "tok_ok", null),
        "idem-cust-topup");

    UUID holdOp = UUID.randomUUID();
    assertEquals(
        holdOp,
        walletOperationsPort.reserveHold(
            holdOp, customer.userId(), 700, "PAY-IDEM-1", new BigDecimal("252.50"), "Hold"));
    // Retry with identical operationId and parameters -> no duplicate hold or ledger entry.
    assertEquals(
        holdOp,
        walletOperationsPort.reserveHold(
            holdOp, customer.userId(), 700, "PAY-IDEM-1", new BigDecimal("252.50"), "Retry"));

    assertEquals(
        1,
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.wallet_holds WHERE payment_reference = 'PAY-IDEM-1'",
            Integer.class));

    // Reusing operationId with different amount must be rejected.
    assertThrows(
        IdempotencyException.class,
        () ->
            walletOperationsPort.reserveHold(
                holdOp,
                customer.userId(),
                700,
                "PAY-IDEM-1",
                new BigDecimal("300.00"),
                "Mismatch"));

    UUID releaseOp = UUID.randomUUID();
    assertEquals(
        releaseOp, walletOperationsPort.releaseHold(releaseOp, "PAY-IDEM-1", "Definitive failure"));
    assertEquals(
        releaseOp, walletOperationsPort.releaseHold(releaseOp, "PAY-IDEM-1", "Retry release"));
    // Different operationId cannot release an already RELEASED hold.
    assertThrows(
        InvalidHoldStateException.class,
        () -> walletOperationsPort.releaseHold(UUID.randomUUID(), "PAY-IDEM-1", "Second release"));

    WalletBalanceResponse afterRelease =
        walletOperationsPort.getBalancesByUserId(customer.userId());
    assertEquals(new BigDecimal("1000.00"), afterRelease.availableBalance());
    assertEquals(new BigDecimal("0.00"), afterRelease.heldBalance());
  }

  @Test
  void agentCashTopUpAndCapturePreserveZeroSumConservation() {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    UserAccount agent =
        userAccountRepository.save(
            UserAccount.register("Agent Cash", "01077771234", "hash", AccountRole.AGENT, now));
    walletRepository.save(Wallet.create(agent, WalletKind.AGENT, now));

    topUpService.topUpByCard(
        new CurrentUser(agent.getId(), AccountRole.AGENT),
        new CardTopUpRequest(new BigDecimal("1000.00"), "tok_ok", null),
        "agent-fund-1");

    AccountResponse customer =
        accountService.registerCustomer(
            new RegisterRequest("Cash Cust", "01088881234", "StrongPass123"));

    TopUpResponse cashResp =
        topUpService.cashTopUpForCustomer(
            new CurrentUser(agent.getId(), AccountRole.AGENT),
            new AgentCashTopUpRequest(customer.userId(), new BigDecimal("500.00")),
            "cash-op-1");
    assertEquals(new BigDecimal("500.00"), cashResp.availableBalance());
    assertEquals(
        new BigDecimal("500.00"),
        walletOperationsPort.getBalancesByUserId(agent.getId()).availableBalance());

    walletOperationsPort.reserveHold(
        UUID.randomUUID(), customer.userId(), 500, "PAY-500", new BigDecimal("352.50"), "Bill");
    UUID captureOp = UUID.randomUUID();
    walletOperationsPort.captureHold(
        captureOp,
        "PAY-500",
        new BigDecimal("350.00"),
        new BigDecimal("2.50"),
        agent.getId(),
        new BigDecimal("1.00"),
        "Completed");
    // Retry capture with same operationId -> idempotent.
    assertEquals(
        captureOp,
        walletOperationsPort.captureHold(
            captureOp,
            "PAY-500",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            agent.getId(),
            new BigDecimal("1.00"),
            "Completed retry"));

    WalletBalanceResponse custBal = walletOperationsPort.getBalancesByUserId(customer.userId());
    assertEquals(new BigDecimal("147.50"), custBal.availableBalance());
    assertEquals(new BigDecimal("0.00"), custBal.heldBalance());
    assertEquals(
        new BigDecimal("501.00"),
        walletOperationsPort.getBalancesByUserId(agent.getId()).availableBalance());

    BigDecimal globalNet =
        jdbcTemplate.queryForObject(
            "SELECT SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE -amount END) FROM dbo.ledger_entries",
            BigDecimal.class);
    assertEquals(0, globalNet.compareTo(BigDecimal.ZERO));
  }

  private boolean attemptHold(
      Integer userId, String ref, CountDownLatch ready, CountDownLatch start) throws Exception {
    ready.countDown();
    start.await();
    try {
      walletOperationsPort.reserveHold(
          UUID.randomUUID(), userId, null, ref, new BigDecimal("352.50"), "HC-4");
      return true;
    } catch (InsufficientFundsException ex) {
      return false;
    }
  }
}
