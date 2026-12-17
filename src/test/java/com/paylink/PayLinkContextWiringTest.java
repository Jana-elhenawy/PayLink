package com.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

import com.paylink.account.port.AccountProfilePort;
import com.paylink.admin.config.AdminConfig;
import com.paylink.admin.controller.AdminAccountBlockController;
import com.paylink.admin.port.NoOpVelocityBlockClearAdapter;
import com.paylink.admin.port.VelocityBlockClearPort;
import com.paylink.admin.repository.AdminAccountRepository;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.admin.service.DatabaseAccountProfilePort;
import com.paylink.audit.controller.AuditController;
import com.paylink.audit.listener.AuditEventListener;
import com.paylink.audit.repository.AuditLogRepository;
import com.paylink.audit.service.AuditService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.RoleAuthorizationInterceptor;
import com.paylink.notification.config.NotificationConfig;
import com.paylink.notification.controller.SupportNotificationController;
import com.paylink.notification.listener.NotificationEventListener;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.repository.NotificationAttemptRepository;
import com.paylink.notification.repository.NotificationRepository;
import com.paylink.notification.service.NotificationRetryScheduler;
import com.paylink.notification.service.NotificationService;
import com.paylink.payment.notification.PaymentNotificationContextAdapter;
import com.paylink.support.config.SupportConfig;
import com.paylink.support.controller.SupportPaymentController;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.UnavailableSupportBillerHistoryAdapter;
import com.paylink.support.port.UnavailableSupportPaymentLookupAdapter;
import com.paylink.support.repository.SupportLedgerRepository;
import com.paylink.support.service.SupportPaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;

/**
 * Verifies full Spring Boot component-scan and bean wiring across all modules (without requiring
 * Docker/SQL Server).
 */
@SpringBootTest(classes = PayLinkContextWiringTest.TestApp.class)
class PayLinkContextWiringTest {

  @Autowired private ApplicationContext context;

  @Test
  void allModuleBeansAndFallbackPortsWireCleanly() {
    assertNotNull(context.getBean(GlobalExceptionHandler.class));
    assertNotNull(context.getBean(RoleAuthorizationInterceptor.class));

    assertNotNull(context.getBean(AuditController.class));
    assertNotNull(context.getBean(AuditService.class));
    assertNotNull(context.getBean(AuditEventListener.class));

    assertNotNull(context.getBean(SupportNotificationController.class));
    assertNotNull(context.getBean(NotificationService.class));
    assertNotNull(context.getBean(NotificationRetryScheduler.class));
    assertNotNull(context.getBean(NotificationEventListener.class));
    assertInstanceOf(
        PaymentNotificationContextAdapter.class,
        context.getBean(PaymentNotificationContextPort.class));

    assertNotNull(context.getBean(SupportPaymentController.class));
    assertNotNull(context.getBean(SupportPaymentService.class));
    assertInstanceOf(
        UnavailableSupportPaymentLookupAdapter.class,
        context.getBean(SupportPaymentLookupPort.class));
    assertInstanceOf(
        UnavailableSupportBillerHistoryAdapter.class,
        context.getBean(SupportBillerHistoryPort.class));

    assertNotNull(context.getBean(AdminAccountBlockController.class));
    assertNotNull(context.getBean(AccountBlockService.class));
    assertInstanceOf(DatabaseAccountProfilePort.class, context.getBean(AccountProfilePort.class));
    assertInstanceOf(
        NoOpVelocityBlockClearAdapter.class, context.getBean(VelocityBlockClearPort.class));
  }

  @Test
  void realPortImplementationsReplaceFallbackBeansWithoutAmbiguity() {
    PaymentNotificationContextPort realContextPort = mock(PaymentNotificationContextPort.class);
    SupportPaymentLookupPort realLookupPort = mock(SupportPaymentLookupPort.class);
    SupportBillerHistoryPort realBillerPort = mock(SupportBillerHistoryPort.class);
    VelocityBlockClearPort realVelocityPort = mock(VelocityBlockClearPort.class);

    new ApplicationContextRunner()
        .withPropertyValues("paylink.notifications.scheduling-enabled=false")
        .withBean(PaymentNotificationContextPort.class, () -> realContextPort)
        .withBean(SupportPaymentLookupPort.class, () -> realLookupPort)
        .withBean(SupportBillerHistoryPort.class, () -> realBillerPort)
        .withBean(VelocityBlockClearPort.class, () -> realVelocityPort)
        .withUserConfiguration(NotificationConfig.class, SupportConfig.class, AdminConfig.class)
        .run(
            runnerContext -> {
              assertEquals(
                  1, runnerContext.getBeansOfType(PaymentNotificationContextPort.class).size());
              assertSame(
                  realContextPort, runnerContext.getBean(PaymentNotificationContextPort.class));

              assertEquals(1, runnerContext.getBeansOfType(SupportPaymentLookupPort.class).size());
              assertSame(realLookupPort, runnerContext.getBean(SupportPaymentLookupPort.class));

              assertEquals(1, runnerContext.getBeansOfType(SupportBillerHistoryPort.class).size());
              assertSame(realBillerPort, runnerContext.getBean(SupportBillerHistoryPort.class));

              assertEquals(1, runnerContext.getBeansOfType(VelocityBlockClearPort.class).size());
              assertSame(realVelocityPort, runnerContext.getBean(VelocityBlockClearPort.class));
            });
  }

  @Configuration
  @EnableAutoConfiguration(
      exclude = {
        DataSourceAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class,
        JpaRepositoriesAutoConfiguration.class,
        FlywayAutoConfiguration.class
      })
  @ComponentScan(
      basePackageClasses = PayLinkApplication.class,
      excludeFilters =
          @ComponentScan.Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class))
  static class TestApp {
    @Bean
    AuditLogRepository auditLogRepository() {
      return mock(AuditLogRepository.class);
    }

    @Bean
    CallerAccountRepository callerAccountRepository() {
      return mock(CallerAccountRepository.class);
    }

    @Bean
    NotificationRepository notificationRepository() {
      return mock(NotificationRepository.class);
    }

    @Bean
    NotificationAttemptRepository notificationAttemptRepository() {
      return mock(NotificationAttemptRepository.class);
    }

    @Bean
    SupportLedgerRepository supportLedgerRepository() {
      return mock(SupportLedgerRepository.class);
    }

    @Bean
    AdminAccountRepository adminAccountRepository() {
      return mock(AdminAccountRepository.class);
    }

    @Bean
    com.paylink.account.repository.UserAccountRepository userAccountRepository() {
      return mock(com.paylink.account.repository.UserAccountRepository.class);
    }

    @Bean
    com.paylink.wallet.repository.WalletRepository walletRepository() {
      return mock(com.paylink.wallet.repository.WalletRepository.class);
    }

    @Bean
    com.paylink.wallet.repository.WalletHoldRepository walletHoldRepository() {
      return mock(com.paylink.wallet.repository.WalletHoldRepository.class);
    }

    @Bean
    com.paylink.ledger.repository.LedgerEntryRepository ledgerEntryRepository() {
      return mock(com.paylink.ledger.repository.LedgerEntryRepository.class);
    }

    @Bean
    com.paylink.ledger.repository.SystemAccountRepository systemAccountRepository() {
      return mock(com.paylink.ledger.repository.SystemAccountRepository.class);
    }

    @Bean
    com.paylink.topup.repository.WalletTopUpRepository walletTopUpRepository() {
      return mock(com.paylink.topup.repository.WalletTopUpRepository.class);
    }

    @Bean
    com.paylink.biller.callback.repository.CallbackEventRepository callbackEventRepository() {
      return mock(com.paylink.biller.callback.repository.CallbackEventRepository.class);
    }

    @Bean
    com.paylink.biller.catalog.repository.BillerRepository billerRepository() {
      return mock(com.paylink.biller.catalog.repository.BillerRepository.class);
    }

    @Bean
    com.paylink.biller.catalog.repository.BillerServiceRepository billerServiceRepository() {
      return mock(com.paylink.biller.catalog.repository.BillerServiceRepository.class);
    }

    @Bean
    com.paylink.payment.commission.repository.AgentCommissionRepository
        agentCommissionRepository() {
      return mock(com.paylink.payment.commission.repository.AgentCommissionRepository.class);
    }

    @Bean
    com.paylink.payment.fraud.repository.VelocityBlockRepository velocityBlockRepository() {
      return mock(com.paylink.payment.fraud.repository.VelocityBlockRepository.class);
    }

    @Bean
    com.paylink.payment.promotion.repository.PromotionRepository promotionRepository() {
      return mock(com.paylink.payment.promotion.repository.PromotionRepository.class);
    }

    @Bean
    com.paylink.payment.refund.repository.RefundRecordRepository refundRecordRepository() {
      return mock(com.paylink.payment.refund.repository.RefundRecordRepository.class);
    }

    @Bean
    com.paylink.payment.repository.PaymentRepository paymentRepository() {
      return mock(com.paylink.payment.repository.PaymentRepository.class);
    }

    @Bean
    com.paylink.payment.usage.repository.DailyUsageRepository dailyUsageRepository() {
      return mock(com.paylink.payment.usage.repository.DailyUsageRepository.class);
    }

    @Bean
    com.paylink.reconciliation.repository.ReconciliationRunRepository
        reconciliationRunRepository() {
      return mock(com.paylink.reconciliation.repository.ReconciliationRunRepository.class);
    }
  }
}
