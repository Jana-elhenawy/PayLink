package com.paylink.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.exception.InvalidSupportQueryException;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportBillerHistoryPort.BillerHistorySnapshot;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.SupportPaymentLookupPort.SupportPaymentDetails;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SupportPaymentIntegrationTest {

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
  }

  @Autowired private SupportPaymentLookupPort paymentLookupAdapter;
  @Autowired private SupportBillerHistoryPort billerHistoryAdapter;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private MockMvc mockMvc;

  private Integer supportUserId;

  @BeforeEach
  void setUpDatabase() {
    jdbcTemplate.update("DELETE FROM dbo.callback_event");
    jdbcTemplate.update("DELETE FROM dbo.payment_state_transitions");
    jdbcTemplate.update("DELETE FROM dbo.payments");
    jdbcTemplate.update("DELETE FROM dbo.user_accounts");

    jdbcTemplate.update(
        """
        INSERT INTO dbo.user_accounts
            (full_name, mobile_number, password_hash, account_role, verification_level)
        VALUES (?, ?, ?, ?, ?)
        """,
        "Support Agent",
        "+201000000999",
        "hashed",
        "SUPPORT",
        "VERIFIED");

    supportUserId =
        jdbcTemplate.queryForObject(
            "SELECT user_account_id FROM dbo.user_accounts WHERE mobile_number = ?",
            Integer.class,
            "+201000000999");
  }

  @Test
  void lookupAdapterSearchesByFiltersAloneCombinedAndPaginated() {
    Instant t1 = Instant.parse("2026-12-10T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-11T10:00:00Z");
    Instant t3 = Instant.parse("2026-12-12T10:00:00Z");

    insertPayment("PAY-IT-1", 101, "COMPLETED", new BigDecimal("100.00"), t1, 0, null, null, null);
    insertPayment("PAY-IT-2", 101, "FAILED", new BigDecimal("200.00"), t2, 1, t2, null, "ERR_01");
    insertPayment("PAY-IT-3", 102, "COMPLETED", new BigDecimal("300.00"), t3, 0, null, null, null);

    // Status filter alone
    Page<SupportPaymentSummaryDto> completed =
        paymentLookupAdapter.search("COMPLETED", null, null, null, PageRequest.of(0, 10));
    assertEquals(2, completed.getTotalElements());
    assertEquals(
        List.of("PAY-IT-3", "PAY-IT-1"),
        completed.getContent().stream().map(SupportPaymentSummaryDto::paymentReference).toList());

    // UserId filter alone
    Page<SupportPaymentSummaryDto> user101 =
        paymentLookupAdapter.search(null, 101, null, null, PageRequest.of(0, 10));
    assertEquals(2, user101.getTotalElements());

    // From / to filters alone
    Page<SupportPaymentSummaryDto> range =
        paymentLookupAdapter.search(
            null,
            null,
            Instant.parse("2026-12-10T12:00:00Z"),
            Instant.parse("2026-12-11T12:00:00Z"),
            PageRequest.of(0, 10));
    assertEquals(1, range.getTotalElements());
    assertEquals("PAY-IT-2", range.getContent().getFirst().paymentReference());

    // Combined filters
    Page<SupportPaymentSummaryDto> combined =
        paymentLookupAdapter.search(
            "COMPLETED",
            101,
            Instant.parse("2026-12-10T00:00:00Z"),
            Instant.parse("2026-12-10T23:59:59Z"),
            PageRequest.of(0, 10));
    assertEquals(1, combined.getTotalElements());
    assertEquals("PAY-IT-1", combined.getContent().getFirst().paymentReference());

    // Pagination page 0 and page 1
    Page<SupportPaymentSummaryDto> page0 =
        paymentLookupAdapter.search(null, null, null, null, PageRequest.of(0, 2));
    Page<SupportPaymentSummaryDto> page1 =
        paymentLookupAdapter.search(null, null, null, null, PageRequest.of(1, 2));
    assertEquals(3, page0.getTotalElements());
    assertEquals(2, page0.getContent().size());
    assertEquals("PAY-IT-3", page0.getContent().getFirst().paymentReference());
    assertEquals("PAY-IT-2", page0.getContent().get(1).paymentReference());
    assertEquals(1, page1.getContent().size());
    assertEquals("PAY-IT-1", page1.getContent().getFirst().paymentReference());

    // Empty result
    Page<SupportPaymentSummaryDto> empty =
        paymentLookupAdapter.search("REFUNDED", null, null, null, PageRequest.of(0, 10));
    assertEquals(0, empty.getTotalElements());
    assertTrue(empty.getContent().isEmpty());

    // Sort whitelist check
    assertThrows(
        InvalidSupportQueryException.class,
        () ->
            paymentLookupAdapter.search(
                null, null, null, null, PageRequest.of(0, 10, Sort.by("password_hash"))));
  }

  @Test
  void lookupAndBillerHistoryAdaptersReturnOrderedTransitionsCallbacksAndRetries() {
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T10:01:00Z");
    Instant t3 = Instant.parse("2026-12-15T10:02:00Z");

    Integer paymentId =
        insertPayment(
            "PAY-HIST-1", 202, "UNKNOWN", new BigDecimal("150.00"), t1, 2, t2, t3, "TIMEOUT");

    insertTransition(paymentId, null, "INITIATED", "CREATE", t1);
    insertTransition(paymentId, "INITIATED", "UNKNOWN", "BILLER_TIMEOUT", t2);

    insertCallback("PAY-HIST-1", "CONFIRMED", "PROCESSED", false, t2);
    insertCallback("PAY-HIST-1", "CONFIRMED", "DUPLICATE", true, t3);

    Optional<SupportPaymentDetails> detailsOpt = paymentLookupAdapter.findByReference("PAY-HIST-1");
    assertTrue(detailsOpt.isPresent());
    SupportPaymentDetails details = detailsOpt.get();
    assertEquals("PAY-HIST-1", details.paymentReference());
    assertEquals("UNKNOWN", details.state());
    assertNull(details.terminalId());
    assertEquals(2, details.stateTransitions().size());
    assertEquals("INITIATED", details.stateTransitions().get(0).toState());
    assertEquals("UNKNOWN", details.stateTransitions().get(1).toState());

    BillerHistorySnapshot history = billerHistoryAdapter.findByPaymentReference("PAY-HIST-1");
    assertEquals(1, history.billerResponses().size());
    assertEquals("TIMEOUT", history.billerResponses().getFirst().responseCode());
    assertEquals(2, history.callbacks().size());
    assertFalse(history.callbacks().get(0).duplicateIgnored());
    assertTrue(history.callbacks().get(1).duplicateIgnored());
    assertEquals(1, history.retryAttempts().size());
    assertEquals(2, history.retryAttempts().getFirst().attemptNumber());

    // Missing payment: lookup empty, biller history empty (never 404)
    assertTrue(paymentLookupAdapter.findByReference("PAY-MISSING").isEmpty());
    BillerHistorySnapshot missingHistory =
        billerHistoryAdapter.findByPaymentReference("PAY-MISSING");
    assertTrue(missingHistory.billerResponses().isEmpty());
    assertTrue(missingHistory.callbacks().isEmpty());
    assertTrue(missingHistory.retryAttempts().isEmpty());

    // Payment with no history (INITIATED, 0 retries, no callbacks)
    insertPayment("PAY-CLEAN", 202, "INITIATED", new BigDecimal("50.00"), t1, 0, null, null, null);
    BillerHistorySnapshot cleanHistory = billerHistoryAdapter.findByPaymentReference("PAY-CLEAN");
    assertTrue(cleanHistory.billerResponses().isEmpty());
    assertTrue(cleanHistory.callbacks().isEmpty());
    assertTrue(cleanHistory.retryAttempts().isEmpty());
  }

  @Test
  void supportEndpointsReturnRealDataFromDbAndHandle404And400() throws Exception {
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T10:01:00Z");
    Integer paymentId =
        insertPayment(
            "PAY-E2E-1", 303, "COMPLETED", new BigDecimal("250.00"), t1, 0, null, null, null);
    insertTransition(paymentId, "INITIATED", "COMPLETED", "CALLBACK_CONFIRMED", t2);
    insertCallback("PAY-E2E-1", "CONFIRMED", "PROCESSED", false, t2);

    // Search endpoint returns real DB rows
    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .param("status", "COMPLETED")
                .param("userId", "303"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].paymentReference").value("PAY-E2E-1"))
        .andExpect(jsonPath("$.content[0].state").value("COMPLETED"));

    // History endpoint returns real DB rows
    mockMvc
        .perform(
            get("/api/support/payments/PAY-E2E-1/history")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paymentReference").value("PAY-E2E-1"))
        .andExpect(jsonPath("$.stateTransitions[0].toState").value("COMPLETED"))
        .andExpect(jsonPath("$.callbacks[0].callbackStatus").value("CONFIRMED"))
        .andExpect(jsonPath("$.callbacks[0].duplicateIgnored").value(false));

    // Missing payment returns 404 PAYMENT_NOT_FOUND
    mockMvc
        .perform(
            get("/api/support/payments/PAY-DOES-NOT-EXIST/history")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));

    // Invalid parameters return 400 INVALID_INPUT
    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .param("userId", "0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, supportUserId.toString())
                .param("from", "not-an-instant"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
  }

  @Test
  void searchHandlesNullPageableSafely() {
    Page<SupportPaymentSummaryDto> empty =
        paymentLookupAdapter.search("COMPLETED", 99999, null, null, null);
    assertTrue(empty.isEmpty());
    assertEquals(0L, empty.getTotalElements());

    insertPayment(
        "PAY-NULL-PAGE-1",
        404,
        "COMPLETED",
        new BigDecimal("60.00"),
        Instant.now(),
        0,
        null,
        null,
        null);

    Page<SupportPaymentSummaryDto> results =
        paymentLookupAdapter.search("COMPLETED", 404, null, null, null);
    assertEquals(1L, results.getTotalElements());
    assertEquals("PAY-NULL-PAGE-1", results.getContent().getFirst().paymentReference());
  }

  private Integer insertPayment(
      String reference,
      int userId,
      String status,
      BigDecimal billAmount,
      Instant createdAt,
      int retryCount,
      Instant lastRetryAt,
      Instant nextRetryAt,
      String billerErrorCode) {
    BigDecimal fee = new BigDecimal("5.00");
    BigDecimal total = billAmount.add(fee);
    jdbcTemplate.update(
        """
        INSERT INTO dbo.payments (
            reference, idempotency_key, request_hash, user_id, wallet_id,
            biller_code, service_code, account_identifier,
            bill_amount, fee_amount, total_amount, status,
            biller_error_code, retry_count, last_retry_at, next_retry_at,
            created_at, updated_at, version
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
        """,
        reference,
        "idem-" + reference,
        "hash-" + reference,
        userId,
        1000 + userId,
        "ELECTROCO",
        "ELECTRICITY_BILL",
        "ACC-" + userId,
        billAmount,
        fee,
        total,
        status,
        billerErrorCode,
        retryCount,
        toLocalDateTime(lastRetryAt),
        toLocalDateTime(nextRetryAt),
        toLocalDateTime(createdAt),
        toLocalDateTime(createdAt));

    return jdbcTemplate.queryForObject(
        "SELECT id FROM dbo.payments WHERE reference = ?", Integer.class, reference);
  }

  private void insertTransition(
      Integer paymentId, String fromState, String toState, String triggerEvent, Instant at) {
    jdbcTemplate.update(
        """
        INSERT INTO dbo.payment_state_transitions
            (payment_id, from_state, to_state, trigger_event, transitioned_at)
        VALUES (?, ?, ?, ?, ?)
        """,
        paymentId,
        fromState,
        toState,
        triggerEvent,
        toLocalDateTime(at));
  }

  private void insertCallback(
      String paymentReference,
      String outcome,
      String processingStatus,
      boolean conflict,
      Instant receivedAt) {
    UUID eventId = UUID.randomUUID();
    jdbcTemplate.update(
        """
        INSERT INTO dbo.callback_event (
            event_id, event_key, payment_reference, provider_code,
            outcome, processing_status, payload_hash, conflict_flag,
            received_at, processed_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        eventId.toString(),
        "key-" + eventId,
        paymentReference,
        "ELECTROCO",
        outcome,
        processingStatus,
        "payload-" + eventId,
        conflict,
        toLocalDateTime(receivedAt),
        toLocalDateTime(receivedAt));
  }

  private static LocalDateTime toLocalDateTime(Instant instant) {
    return instant != null ? LocalDateTime.ofInstant(instant, ZoneOffset.UTC) : null;
  }
}
