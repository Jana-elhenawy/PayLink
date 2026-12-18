package com.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.dto.RegisterRequest;
import com.paylink.account.repository.UserAccountRepository;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.wallet.Wallet;
import com.paylink.domain.wallet.WalletKind;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.topup.dto.CardTopUpRequest;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full end-to-end integration test over real HTTP, SQL Server Testcontainers, WalletPortAdapter,
 * WalletHoldService, LedgerService, BillerIntegrationService, and MockBillerController.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"billers", "mock-billers"})
@Testcontainers(disabledWithoutDocker = true)
class EndToEndPaymentIntegrationTest {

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
    registry.add("ELECTROCO_SIGNING_SECRET", () -> "e2e-electro-secret");
    registry.add("TOPUPNET_CALLBACK_SECRET", () -> "e2e-topupnet-secret");
  }

  @LocalServerPort private int port;

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private BillerIntegrationProperties billerProperties;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private WalletRepository walletRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  @BeforeEach
  void configureMockBillerUrls() {
    String baseUrl = "http://localhost:" + port;
    billerProperties.getProviders().get("ELECTROCO").setBaseUrl(baseUrl);
    billerProperties.getProviders().get("AQUACO").setBaseUrl(baseUrl);
    billerProperties.getProviders().get("TOPUPNET").setBaseUrl(baseUrl);
    billerProperties.getMock().setScenario("SUCCESS");
    billerProperties.getMock().setDelayMillis(0);
  }

  @Test
  void fullPaymentLifecycleAcrossWalletLedgerBillerAndNotifications() {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    UserAccount admin =
        userAccountRepository.save(
            UserAccount.register("E2E Admin", "01099990001", "hash", AccountRole.ADMIN, now));

    seedBillerAndService(admin.getId(), "ELECTROCO", "ElectroCo", "UTILITY", "ELECTRICITY");
    seedBillerAndService(admin.getId(), "AQUACO", "AquaCo", "UTILITY", "WATER");

    // 1. Register customer and top up 500.00 EGP
    ResponseEntity<AccountResponse> regResp =
        restTemplate.postForEntity(
            "/api/accounts/register",
            new RegisterRequest("E2E Customer", "01099990002", "StrongPass123"),
            AccountResponse.class);
    assertEquals(HttpStatus.CREATED, regResp.getStatusCode());
    AccountResponse customer = regResp.getBody();
    assertNotNull(customer);

    ResponseEntity<TopUpResponse> topUpResp =
        restTemplate.exchange(
            "/api/wallets/me/top-ups/card",
            HttpMethod.POST,
            new HttpEntity<>(
                new CardTopUpRequest(new BigDecimal("500.00"), "tok_ok", null),
                headers(customer.userId(), "e2e-topup-1")),
            TopUpResponse.class);
    assertEquals(HttpStatus.CREATED, topUpResp.getStatusCode());

    // 1b. List active billers (GET /api/v1/billers) and run bill inquiry (POST
    // /api/v1/payments/inquiries)
    ResponseEntity<List> billersResp =
        restTemplate.exchange(
            "/api/v1/billers",
            HttpMethod.GET,
            new HttpEntity<>(headers(customer.userId(), null)),
            List.class);
    assertEquals(HttpStatus.OK, billersResp.getStatusCode());
    assertNotNull(billersResp.getBody());
    assertEquals(2, billersResp.getBody().size());

    ResponseEntity<Map> inquiryResp =
        restTemplate.exchange(
            "/api/v1/payments/inquiries",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "billerCode", "ELECTROCO",
                    "serviceCode", "ELECTRICITY",
                    "accountIdentifier", "MTR-E2E-1"),
                headers(customer.userId(), null)),
            Map.class);
    assertEquals(HttpStatus.OK, inquiryResp.getStatusCode());
    assertNotNull(inquiryResp.getBody());
    assertEquals("ELECTROCO", inquiryResp.getBody().get("billerCode"));
    assertEquals("350.0", String.valueOf(inquiryResp.getBody().get("billAmount")));
    assertEquals("2.5", String.valueOf(inquiryResp.getBody().get("fee")));
    assertEquals("352.5", String.valueOf(inquiryResp.getBody().get("totalAmount")));

    // 2. Successful ElectroCo payment (100.00 EGP + 2.50 fee = 102.50 total)
    ResponseEntity<PaymentResponse> payOk =
        restTemplate.exchange(
            "/api/v1/payments",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "userId",
                    customer.userId(),
                    "walletId",
                    customer.walletId(),
                    "billerCode",
                    "ELECTROCO",
                    "serviceCode",
                    "ELECTRICITY",
                    "accountIdentifier",
                    "MTR-E2E-1",
                    "amount",
                    new BigDecimal("100.00")),
                headers(customer.userId(), "e2e-pay-ok-1")),
            PaymentResponse.class);
    assertEquals(HttpStatus.OK, payOk.getStatusCode());
    PaymentResponse completed = payOk.getBody();
    assertNotNull(completed);
    assertEquals(PaymentStatus.COMPLETED, completed.status());
    assertEquals(new BigDecimal("2.50"), completed.fee());
    assertEquals(new BigDecimal("102.50"), completed.totalAmount());

    WalletBalanceResponse afterSuccess = getBalance(customer.userId());
    assertEquals(new BigDecimal("397.50"), afterSuccess.availableBalance());
    assertEquals(new BigDecimal("0.00"), afterSuccess.heldBalance());

    Integer captureEntries =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.ledger_entries WHERE payment_reference = ? AND entry_type = 'PAYMENT_CAPTURE'",
            Integer.class,
            completed.reference());
    assertEquals(2, captureEntries);

    Integer notificationCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.notifications WHERE payment_reference = ?",
            Integer.class,
            completed.reference());
    assertTrue(notificationCount != null && notificationCount >= 1);

    // 3. AquaCo refusal (HC-3) -> FAILED & hold released back to 397.50 EGP
    billerProperties.getMock().setScenario("REFUSED");
    PaymentResponse refused;
    try {
      ResponseEntity<PaymentResponse> payRefused =
          restTemplate.exchange(
              "/api/v1/payments",
              HttpMethod.POST,
              new HttpEntity<>(
                  Map.of(
                      "userId",
                      customer.userId(),
                      "walletId",
                      customer.walletId(),
                      "billerCode",
                      "AQUACO",
                      "serviceCode",
                      "WATER",
                      "accountIdentifier",
                      "WTR-E2E-1",
                      "amount",
                      new BigDecimal("100.00")),
                  headers(customer.userId(), "e2e-pay-ref-1")),
              PaymentResponse.class);
      assertEquals(HttpStatus.OK, payRefused.getStatusCode());
      refused = payRefused.getBody();
    } finally {
      billerProperties.getMock().setScenario("SUCCESS");
    }
    assertNotNull(refused);
    assertEquals(PaymentStatus.FAILED, refused.status());
    WalletBalanceResponse afterRefusal = getBalance(customer.userId());
    assertEquals(new BigDecimal("397.50"), afterRefusal.availableBalance());
    assertEquals(new BigDecimal("0.00"), afterRefusal.heldBalance());

    // 4. Unknown biller outcome -> UNKNOWN & funds remain held (available=295.00, held=102.50)
    billerProperties.getMock().setScenario("UNKNOWN");
    PaymentResponse unknown;
    try {
      ResponseEntity<PaymentResponse> payUnknown =
          restTemplate.exchange(
              "/api/v1/payments",
              HttpMethod.POST,
              new HttpEntity<>(
                  Map.of(
                      "userId",
                      customer.userId(),
                      "walletId",
                      customer.walletId(),
                      "billerCode",
                      "ELECTROCO",
                      "serviceCode",
                      "ELECTRICITY",
                      "accountIdentifier",
                      "MTR-E2E-2",
                      "amount",
                      new BigDecimal("100.00")),
                  headers(customer.userId(), "e2e-pay-unk-1")),
              PaymentResponse.class);
      assertEquals(HttpStatus.OK, payUnknown.getStatusCode());
      unknown = payUnknown.getBody();
    } finally {
      billerProperties.getMock().setScenario("SUCCESS");
    }
    assertNotNull(unknown);
    assertEquals(PaymentStatus.UNKNOWN, unknown.status());
    WalletBalanceResponse afterUnknown = getBalance(customer.userId());
    assertEquals(new BigDecimal("295.00"), afterUnknown.availableBalance());
    assertEquals(new BigDecimal("102.50"), afterUnknown.heldBalance());

    // 5. Agent-initiated payment -> credits 40% of 2.50 EGP fee (1.00 EGP) to agent wallet
    UserAccount agent =
        userAccountRepository.save(
            UserAccount.register("E2E Agent", "01099990003", "hash", AccountRole.AGENT, now));
    Wallet agentWallet = walletRepository.save(Wallet.create(agent, WalletKind.AGENT, now));

    ResponseEntity<PaymentResponse> agentPay =
        restTemplate.exchange(
            "/api/v1/payments",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "userId",
                    customer.userId(),
                    "walletId",
                    customer.walletId(),
                    "agentId",
                    agent.getId(),
                    "agentWalletId",
                    agentWallet.getId(),
                    "billerCode",
                    "ELECTROCO",
                    "serviceCode",
                    "ELECTRICITY",
                    "accountIdentifier",
                    "MTR-E2E-3",
                    "amount",
                    new BigDecimal("100.00")),
                headers(agent.getId(), "e2e-pay-agent-1")),
            PaymentResponse.class);
    assertEquals(HttpStatus.OK, agentPay.getStatusCode());
    assertNotNull(agentPay.getBody());
    assertEquals(PaymentStatus.COMPLETED, agentPay.getBody().status());

    WalletBalanceResponse agentBalance = getBalance(agent.getId());
    assertEquals(new BigDecimal("1.00"), agentBalance.availableBalance());
  }

  private void seedBillerAndService(
      Integer adminId, String billerCode, String name, String category, String serviceCode) {
    HttpEntity<Map<String, Object>> billerReq =
        new HttpEntity<>(
            Map.of(
                "billerCode", billerCode,
                "billerName", name,
                "billerType", category,
                "providerCode", billerCode),
            headers(adminId, null));
    ResponseEntity<String> billerResp =
        restTemplate.postForEntity("/api/v1/admin/billers", billerReq, String.class);
    assertEquals(HttpStatus.CREATED, billerResp.getStatusCode(), billerResp.getBody());

    HttpEntity<Map<String, Object>> serviceReq =
        new HttpEntity<>(
            Map.of(
                "serviceCode",
                serviceCode,
                "serviceName",
                serviceCode,
                "serviceCategory",
                category,
                "requiredFields",
                List.of("ACCOUNT"),
                "minAmount",
                new BigDecimal("5.00"),
                "maxAmount",
                new BigDecimal("10000.00"),
                "inquirySupported",
                true),
            headers(adminId, null));
    ResponseEntity<String> serviceResp =
        restTemplate.postForEntity(
            "/api/v1/admin/billers/" + billerCode + "/services", serviceReq, String.class);
    assertEquals(HttpStatus.CREATED, serviceResp.getStatusCode(), serviceResp.getBody());
  }

  private WalletBalanceResponse getBalance(Integer userId) {
    ResponseEntity<WalletBalanceResponse> resp =
        restTemplate.exchange(
            "/api/wallets/me",
            HttpMethod.GET,
            new HttpEntity<>(headers(userId, null)),
            WalletBalanceResponse.class);
    assertEquals(HttpStatus.OK, resp.getStatusCode());
    return resp.getBody();
  }

  private static HttpHeaders headers(Integer callerId, String idempotencyKey) {
    HttpHeaders h = new HttpHeaders();
    h.setContentType(MediaType.APPLICATION_JSON);
    h.set(HeaderCurrentUserProvider.CALLER_ID_HEADER, String.valueOf(callerId));
    if (idempotencyKey != null) {
      h.set("Idempotency-Key", idempotencyKey);
    }
    return h;
  }
}
