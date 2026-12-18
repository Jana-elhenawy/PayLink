package com.paylink.notification.config;

import com.paylink.notification.adapter.JdbcPaymentNotificationContextAdapter;
import com.paylink.notification.port.PaymentNotificationContextPort;
import com.paylink.notification.provider.UnavailablePaymentNotificationContextAdapter;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Enables {@link NotificationProperties} and fallback notification ports.
 *
 * <p>Spring scheduling is enabled separately so module schedulers can be toggled independently.
 */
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
}
