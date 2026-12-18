package com.paylink.notification.config;

import com.paylink.notification.adapter.JdbcPaymentNotificationContextAdapter;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.provider.UnavailablePaymentNotificationContextAdapter;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables {@link NotificationProperties}, fallback ports, and scheduled notification retries. */
@Configuration
@EnableConfigurationProperties(NotificationProperties.class)
public class NotificationConfig {

  @Bean
  @ConditionalOnMissingBean(Clock.class)
  public Clock notificationClock() {
    return Clock.systemUTC();
  }

  @Bean
  @ConditionalOnMissingBean(PaymentNotificationContextPort.class)
  public PaymentNotificationContextPort paymentNotificationContextPort(
      ObjectProvider<NamedParameterJdbcTemplate> jdbcTemplateProvider) {
    NamedParameterJdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    if (jdbcTemplate != null) {
      return new JdbcPaymentNotificationContextAdapter(jdbcTemplate);
    }
    return new UnavailablePaymentNotificationContextAdapter();
  }

  @Configuration
  @EnableScheduling
  @ConditionalOnProperty(
      name = "paylink.notifications.scheduling-enabled",
      havingValue = "true",
      matchIfMissing = true)
  static class SchedulingConfig {}
}
