package com.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.account.repository.UserAccountRepository;
import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.factory.BillerAdapterFactory;
import com.paylink.biller.integration.aquaco.AquaCoAdapter;
import com.paylink.biller.integration.electroco.ElectroCoAdapter;
import com.paylink.biller.integration.topupnet.TopUpNetAdapter;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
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
 * Verifies Flyway V44 biller catalog seed data, idempotency, public/admin authorization, unknown
 * biller/service errors, and BillerAdapterFactory resolution under the billers profile.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"billers", "mock-billers"})
@Testcontainers(disabledWithoutDocker = true)
class BillerCatalogSeedIntegrationTest {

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
    registry.add("ELECTROCO_SIGNING_SECRET", () -> "seed-test-electro-secret");
    registry.add("TOPUPNET_CALLBACK_SECRET", () -> "seed-test-topupnet-secret");
  }

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private BillerCatalogService billerCatalogService;
  @Autowired private BillerAdapterFactory billerAdapterFactory;
  @Autowired private UserAccountRepository userAccountRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private Flyway flyway;

  @Test
  void seededCatalogIsActiveIdempotentAuthorizedAndResolvesAdapters() {
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    UserAccount customer =
        userAccountRepository.save(
            UserAccount.register(
                "Seed Customer", "01011112222", "hash", AccountRole.CUSTOMER, now));
    UserAccount admin =
        userAccountRepository.save(
            UserAccount.register("Seed Admin", "01011113333", "hash", AccountRole.ADMIN, now));

    // 1. All 3 billers and services are seeded, active, and non-duplicated
    assertEquals(
        1,
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.biller WHERE biller_code = 'ELECTROCO' AND active = 1",
            Integer.class));
    assertEquals(
        1,
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.biller WHERE biller_code = 'AQUACO' AND active = 1",
            Integer.class));
    assertEquals(
        1,
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.biller WHERE biller_code = 'TOPUPNET' AND active = 1",
            Integer.class));
    assertEquals(
        3,
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM dbo.service WHERE active = 1", Integer.class));

    // Re-running Flyway migrate is a safe no-op with zero duplicates
    flyway.migrate();
    assertEquals(3, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.biller", Integer.class));
    assertEquals(3, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.service", Integer.class));

    // 2. Public catalog returns all 3 active billers and services for CUSTOMER
    ResponseEntity<List<BillerCatalogResponse>> listResp =
        restTemplate.exchange(
            "/api/v1/billers",
            HttpMethod.GET,
            new HttpEntity<>(headers(customer.getId())),
            new ParameterizedTypeReference<>() {});
    assertEquals(HttpStatus.OK, listResp.getStatusCode());
    List<BillerCatalogResponse> catalog = listResp.getBody();
    assertNotNull(catalog);
    assertEquals(3, catalog.size());

    BillerServiceCatalogResponse electroService =
        restTemplate
            .exchange(
                "/api/v1/billers/ELECTROCO/services/ELECTRICITY",
                HttpMethod.GET,
                new HttpEntity<>(headers(customer.getId())),
                BillerServiceCatalogResponse.class)
            .getBody();
    assertNotNull(electroService);
    assertEquals(List.of("METER_NUMBER"), electroService.requiredFields());
    assertEquals(new BigDecimal("5.00"), electroService.minAmount());
    assertEquals(new BigDecimal("10000.00"), electroService.maxAmount());
    assertTrue(electroService.inquirySupported());

    BillerServiceCatalogResponse aquaService =
        restTemplate
            .exchange(
                "/api/v1/billers/AQUACO/services/WATER",
                HttpMethod.GET,
                new HttpEntity<>(headers(customer.getId())),
                BillerServiceCatalogResponse.class)
            .getBody();
    assertNotNull(aquaService);
    assertEquals(List.of("ACCOUNT_NUMBER"), aquaService.requiredFields());
    assertEquals(new BigDecimal("5.00"), aquaService.minAmount());
    assertEquals(new BigDecimal("10000.00"), aquaService.maxAmount());
    assertTrue(aquaService.inquirySupported());

    BillerServiceCatalogResponse topUpService =
        restTemplate
            .exchange(
                "/api/v1/billers/TOPUPNET/services/MOBILE_TOPUP",
                HttpMethod.GET,
                new HttpEntity<>(headers(customer.getId())),
                BillerServiceCatalogResponse.class)
            .getBody();
    assertNotNull(topUpService);
    assertEquals(List.of("MOBILE_NUMBER"), topUpService.requiredFields());
    assertEquals(new BigDecimal("5.00"), topUpService.minAmount());
    assertEquals(new BigDecimal("1000.00"), topUpService.maxAmount());
    assertFalse(topUpService.inquirySupported());

    // 3. Unknown biller returns 404 BILLER_NOT_FOUND; unknown service returns 400
    // UNSUPPORTED_SERVICE
    ResponseEntity<Map<String, Object>> unknownBiller =
        restTemplate.exchange(
            "/api/v1/billers/UNKNOWN_CO",
            HttpMethod.GET,
            new HttpEntity<>(headers(customer.getId())),
            new ParameterizedTypeReference<>() {});
    assertEquals(HttpStatus.NOT_FOUND, unknownBiller.getStatusCode());
    assertEquals("BILLER_NOT_FOUND", unknownBiller.getBody().get("code"));

    ResponseEntity<Map<String, Object>> unknownService =
        restTemplate.exchange(
            "/api/v1/billers/ELECTROCO/services/UNKNOWN_SVC",
            HttpMethod.GET,
            new HttpEntity<>(headers(customer.getId())),
            new ParameterizedTypeReference<>() {});
    assertEquals(HttpStatus.BAD_REQUEST, unknownService.getStatusCode());
    assertEquals("UNSUPPORTED_SERVICE", unknownService.getBody().get("code"));

    // 4. Admin authorization is enforced on catalog administration endpoints
    ResponseEntity<String> unauthAdmin =
        restTemplate.postForEntity(
            "/api/v1/admin/billers",
            Map.of(
                "billerCode", "NETCO",
                "billerName", "NetCo",
                "billerType", "INTERNET",
                "providerCode", "NETCO"),
            String.class);
    assertEquals(HttpStatus.UNAUTHORIZED, unauthAdmin.getStatusCode());

    ResponseEntity<String> customerAdmin =
        restTemplate.exchange(
            "/api/v1/admin/billers",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "billerCode", "NETCO",
                    "billerName", "NetCo",
                    "billerType", "INTERNET",
                    "providerCode", "NETCO"),
                headers(customer.getId())),
            String.class);
    assertEquals(HttpStatus.FORBIDDEN, customerAdmin.getStatusCode());

    ResponseEntity<BillerCatalogResponse> validAdminCreate =
        restTemplate.exchange(
            "/api/v1/admin/billers",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "billerCode", "NETCO",
                    "billerName", "NetCo",
                    "billerType", "INTERNET",
                    "providerCode", "NETCO"),
                headers(admin.getId())),
            BillerCatalogResponse.class);
    assertEquals(HttpStatus.CREATED, validAdminCreate.getStatusCode());

    // 5. Provider codes resolve to the expected adapters
    BillerAdapter electroAdapter =
        billerAdapterFactory.adapterFor(
            billerCatalogService.routingFor("ELECTROCO", "ELECTRICITY"));
    BillerAdapter aquaAdapter =
        billerAdapterFactory.adapterFor(billerCatalogService.routingFor("AQUACO", "WATER"));
    BillerAdapter topUpAdapter =
        billerAdapterFactory.adapterFor(
            billerCatalogService.routingFor("TOPUPNET", "MOBILE_TOPUP"));

    assertInstanceOf(ElectroCoAdapter.class, electroAdapter);
    assertInstanceOf(AquaCoAdapter.class, aquaAdapter);
    assertInstanceOf(TopUpNetAdapter.class, topUpAdapter);
  }

  private static HttpHeaders headers(Integer callerId) {
    HttpHeaders h = new HttpHeaders();
    h.setContentType(MediaType.APPLICATION_JSON);
    h.set(HeaderCurrentUserProvider.CALLER_ID_HEADER, String.valueOf(callerId));
    return h;
  }
}
