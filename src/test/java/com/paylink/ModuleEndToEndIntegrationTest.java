package com.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.notification.provider.StubSmsProvider;
import com.paylink.notification.service.NotificationRetryScheduler;
import com.paylink.payment.event.PaymentCompletedEvent;
import com.paylink.payment.event.PaymentFailedEvent;
import com.paylink.payment.event.PaymentRefundedEvent;
import com.paylink.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end integration test against real SQL Server + Flyway verifying notifications (including
 * HC-5 SMS outage retries and scheduler), admin block/unblock + velocity-block clearing, audit log
 * persistence/API, and reconciliation discrepancy event handling.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ModuleEndToEndIntegrationTest {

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
    registry.add("paylink.notifications.scheduling-enabled", () -> "false");
    registry.add("paylink.notifications.sms.fail-always", () -> "true");
    registry.add("paylink.notifications.max-retries", () -> "3");
    registry.add("paylink.notifications.retry-interval", () -> "PT0S");
  }

  @Autowired private ApplicationEventPublisher eventPublisher;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private NotificationRetryScheduler retryScheduler;
  @Autowired private StubSmsProvider stubSmsProvider;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private MockMvc mockMvc;

  private Integer supportUserId;
  private Integer adminUserId;
  private Integer customerUserId;

  @BeforeEach
  void cleanAndSeedUsers() {
    stubSmsProvider.setFailAlways(true);
    jdbcTemplate.update("DELETE FROM dbo.notification_attempts");
    jdbcTemplate.update("DELETE FROM dbo.notifications");
    jdbcTemplate.update("DELETE FROM dbo.velocity_blocks");
    jdbcTemplate.update("DELETE FROM dbo.payments");
    jdbcTemplate.update("DELETE FROM dbo.user_accounts");

    supportUserId = insertUser("Support Staff", "+201000000101", "SUPPORT");
    adminUserId = insertUser("Admin Staff", "+201000000102", "ADMIN");
    customerUserId = insertUser("Customer One", "+201000000103", "CUSTOMER");
  }

  @Test
  void paymentEventsTriggerNotificationsHc5RetriesAuditAndReconciliationInRealDb()
      throws Exception {
    Instant now = Instant.parse("2026-12-17T12:00:00Z");
    Integer completedId =
        insertPayment("PAY-MOD-1", customerUserId, "COMPLETED", new BigDecimal("100.00"), now);
    Integer failedId =
        insertPayment("PAY-MOD-2", customerUserId, "FAILED", new BigDecimal("50.00"), now);
    Integer refundedId =
        insertPayment("PAY-MOD-3", customerUserId, "REFUNDED", new BigDecimal("75.00"), now);

    transactionTemplate.executeWithoutResult(
        status -> {
          eventPublisher.publishEvent(
              new PaymentCompletedEvent(
                  completedId, "PAY-MOD-1", "ELECTROCO", new BigDecimal("102.00"), now));
          eventPublisher.publishEvent(
              new PaymentFailedEvent(failedId, "PAY-MOD-2", "BILLER_ERR", "Rejected", now));
          eventPublisher.publishEvent(
              new PaymentRefundedEvent(
                  refundedId, "PAY-MOD-3", new BigDecimal("77.00"), "Timeout refund", now));
          eventPublisher.publishEvent(
              new ReconciliationDiscrepancyDetectedEvent(
                  1,
                  "ELECTROCO",
                  LocalDate.of(2026, 12, 17),
                  "PAY-MOD-2",
                  DiscrepancyType.AMOUNT_MISMATCH,
                  DiscrepancySeverity.CRITICAL,
                  new BigDecimal("52.00"),
                  new BigDecimal("50.00"),
                  now));
        });

    // Verify notification rows created with real userId from dbo.payments
    List<Map<String, Object>> notifications =
        jdbcTemplate.queryForList(
            "SELECT payment_reference, user_id, channel, status, attempts FROM dbo.notifications WHERE payment_reference = 'PAY-MOD-1' ORDER BY channel");
    assertEquals(2, notifications.size());
    assertEquals(customerUserId, notifications.get(0).get("user_id"));
    assertEquals("DELIVERED", notifications.get(0).get("status")); // PUSH
    assertEquals("PENDING", notifications.get(1).get("status")); // SMS outage
    assertEquals(1, notifications.get(1).get("attempts"));

    // Drive HC-5 retries via scheduler (PT0S retry-interval allows immediate retry)
    for (int i = 0; i < 3; i++) {
      retryScheduler.pollAndRetry();
    }

    Map<String, Object> smsAfterRetries =
        jdbcTemplate.queryForMap(
            "SELECT notification_id, status, attempts FROM dbo.notifications WHERE payment_reference = 'PAY-MOD-1' AND channel = 'SMS'");
    assertEquals("UNDELIVERED", smsAfterRetries.get("status"));
    assertEquals(4, smsAfterRetries.get("attempts"));

    Integer attemptRows =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.notification_attempts WHERE notification_id = ?",
            Integer.class,
            smsAfterRetries.get("notification_id"));
    assertEquals(4, attemptRows);

    // Support notifications endpoint returns real DB notifications
    mockMvc
        .perform(
            get("/api/support/notifications")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .param("paymentReference", "PAY-MOD-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    // Audit API returns event consumer audit logs (including ReconciliationDiscrepancyDetected)
    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, adminUserId.toString())
                .param("entityId", "PAY-MOD-2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    // Support payment search returns real DB payments and blocks unauthorized roles
    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .param("userId", customerUserId.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(3));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, customerUserId.toString()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
  }

  @Test
  void rolledBackPaymentTransactionProducesNoAuditLogAndNoNotifications() {
    Instant now = Instant.parse("2026-12-17T12:30:00Z");
    Integer rolledBackId =
        insertPayment("PAY-ROLLBACK-1", customerUserId, "COMPLETED", new BigDecimal("40.00"), now);

    transactionTemplate.executeWithoutResult(
        status -> {
          eventPublisher.publishEvent(
              new PaymentCompletedEvent(
                  rolledBackId, "PAY-ROLLBACK-1", "ELECTROCO", new BigDecimal("42.00"), now));
          status.setRollbackOnly();
        });

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.audit_logs WHERE entity_id = 'PAY-ROLLBACK-1'",
            Integer.class);
    assertEquals(0, auditCount);

    Integer notificationCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.notifications WHERE payment_reference = 'PAY-ROLLBACK-1'",
            Integer.class);
    assertEquals(0, notificationCount);
  }

  @Test
  void notificationSucceedingOnSecondAttemptStopsRetrying() {
    Instant now = Instant.parse("2026-12-17T13:00:00Z");
    Integer paymentId =
        insertPayment("PAY-RETRY-2", customerUserId, "COMPLETED", new BigDecimal("80.00"), now);

    transactionTemplate.executeWithoutResult(
        status ->
            eventPublisher.publishEvent(
                new PaymentCompletedEvent(
                    paymentId, "PAY-RETRY-2", "ELECTROCO", new BigDecimal("82.00"), now)));

    Map<String, Object> beforeRetry =
        jdbcTemplate.queryForMap(
            "SELECT status, attempts FROM dbo.notifications WHERE payment_reference = 'PAY-RETRY-2' AND channel = 'SMS'");
    assertEquals("PENDING", beforeRetry.get("status"));
    assertEquals(1, beforeRetry.get("attempts"));

    // Recover SMS provider before 2nd attempt
    stubSmsProvider.setFailAlways(false);
    retryScheduler.pollAndRetry();

    Map<String, Object> afterSecondAttempt =
        jdbcTemplate.queryForMap(
            "SELECT status, attempts FROM dbo.notifications WHERE payment_reference = 'PAY-RETRY-2' AND channel = 'SMS'");
    assertEquals("DELIVERED", afterSecondAttempt.get("status"));
    assertEquals(2, afterSecondAttempt.get("attempts"));

    // Subsequent scheduler runs must not retry an already-delivered notification
    retryScheduler.pollAndRetry();
    Map<String, Object> afterExtraPoll =
        jdbcTemplate.queryForMap(
            "SELECT status, attempts FROM dbo.notifications WHERE payment_reference = 'PAY-RETRY-2' AND channel = 'SMS'");
    assertEquals("DELIVERED", afterExtraPoll.get("status"));
    assertEquals(2, afterExtraPoll.get("attempts"));
  }

  @Test
  void adminBlockAndUnblockUpdateAccountClearVelocityBlocksAndWriteAuditLogs() throws Exception {
    jdbcTemplate.update(
        "INSERT INTO dbo.velocity_blocks (user_id, blocked_until, reason_code) VALUES (?, DATEADD(HOUR, 1, SYSUTCDATETIME()), ?)",
        customerUserId,
        "VELOCITY_LIMIT");

    mockMvc
        .perform(
            post("/api/admin/accounts/" + customerUserId + "/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .contentType("application/json")
                .content("{\"reason\":\"Suspicious activity\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blocked").value(true));

    Boolean isBlocked =
        jdbcTemplate.queryForObject(
            "SELECT is_blocked FROM dbo.user_accounts WHERE user_account_id = ?",
            Boolean.class,
            customerUserId);
    assertTrue(isBlocked);

    mockMvc
        .perform(
            post("/api/admin/accounts/" + customerUserId + "/unblock")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .contentType("application/json")
                .content("{\"reason\":\"Cleared by support\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blocked").value(false));

    Boolean isBlockedAfter =
        jdbcTemplate.queryForObject(
            "SELECT is_blocked FROM dbo.user_accounts WHERE user_account_id = ?",
            Boolean.class,
            customerUserId);
    assertFalse(isBlockedAfter);

    Integer activeVelocityBlocks =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.velocity_blocks WHERE user_id = ? AND blocked_until > SYSUTCDATETIME()",
            Integer.class,
            customerUserId);
    assertEquals(0, activeVelocityBlocks);

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.audit_logs WHERE entity_type = 'USER_ACCOUNT' AND entity_id = ?",
            Integer.class,
            customerUserId.toString());
    assertNotNull(auditCount);
    assertTrue(auditCount >= 2);
  }

  private Integer insertUser(String name, String mobile, String role) {
    jdbcTemplate.update(
        "INSERT INTO dbo.user_accounts (full_name, mobile_number, password_hash, account_role, verification_level) VALUES (?, ?, ?, ?, ?)",
        name,
        mobile,
        "hash",
        role,
        "VERIFIED");
    return jdbcTemplate.queryForObject(
        "SELECT user_account_id FROM dbo.user_accounts WHERE mobile_number = ?",
        Integer.class,
        mobile);
  }

  private Integer insertPayment(
      String reference, Integer userId, String status, BigDecimal billAmount, Instant at) {
    BigDecimal fee = new BigDecimal("2.00");
    jdbcTemplate.update(
        """
        INSERT INTO dbo.payments (
            reference, idempotency_key, request_hash, user_id, wallet_id,
            biller_code, service_code, account_identifier,
            bill_amount, fee_amount, total_amount, status,
            created_at, updated_at, version
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
        """,
        reference,
        "idem-" + reference,
        "hash-" + reference,
        userId,
        1000 + userId,
        "ELECTROCO",
        "ELECTRICITY",
        "ACC-" + userId,
        billAmount,
        fee,
        billAmount.add(fee),
        status,
        LocalDateTime.ofInstant(at, ZoneOffset.UTC),
        LocalDateTime.ofInstant(at, ZoneOffset.UTC));
    return jdbcTemplate.queryForObject(
        "SELECT id FROM dbo.payments WHERE reference = ?", Integer.class, reference);
  }
}
