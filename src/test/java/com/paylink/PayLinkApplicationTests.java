package com.paylink;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.admin.adapter.JdbcVelocityBlockClearAdapter;
import com.paylink.admin.port.VelocityBlockClearPort;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.payment.notification.PaymentNotificationContextAdapter;
import com.paylink.payment.port.WalletPort;
import com.paylink.support.adapter.JdbcSupportBillerHistoryAdapter;
import com.paylink.support.adapter.JdbcSupportPaymentLookupAdapter;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.wallet.adapter.WalletPortAdapter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PayLinkApplicationTests {

  @Container
  static final MSSQLServerContainer<?> SQL_SERVER =
      new MSSQLServerContainer<>("mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) throws Exception {
    createPayLinkDatabase();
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

  private static void createPayLinkDatabase() throws Exception {
    // SQL Server container does not create application DB automatically (same as compose).
    try (Connection connection =
            DriverManager.getConnection(
                SQL_SERVER.getJdbcUrl() + ";encrypt=true;trustServerCertificate=true",
                SQL_SERVER.getUsername(),
                SQL_SERVER.getPassword());
        Statement statement = connection.createStatement()) {
      statement.execute("IF DB_ID(N'PayLink') IS NULL CREATE DATABASE [PayLink];");
    }
  }

  @Autowired private SupportPaymentLookupPort supportPaymentLookupPort;
  @Autowired private SupportBillerHistoryPort supportBillerHistoryPort;
  @Autowired private PaymentNotificationContextPort paymentNotificationContextPort;
  @Autowired private VelocityBlockClearPort velocityBlockClearPort;
  @Autowired private WalletPort walletPort;

  @Test
  void contextLoadsAndFlywayMigrationsValidateSchema() {
    // If the Spring context starts, Flyway migrations ran and Hibernate validated schema.
    assertTrue(true);
    assertInstanceOf(JdbcSupportPaymentLookupAdapter.class, supportPaymentLookupPort);
    assertInstanceOf(JdbcSupportBillerHistoryAdapter.class, supportBillerHistoryPort);
    assertInstanceOf(PaymentNotificationContextAdapter.class, paymentNotificationContextPort);
    assertInstanceOf(JdbcVelocityBlockClearAdapter.class, velocityBlockClearPort);
    assertInstanceOf(WalletPortAdapter.class, walletPort);
  }
}
