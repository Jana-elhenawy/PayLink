package com.paylink.support.config;

import com.paylink.support.adapter.JdbcSupportBillerHistoryAdapter;
import com.paylink.support.adapter.JdbcSupportPaymentLookupAdapter;
import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.UnavailableSupportBillerHistoryAdapter;
import com.paylink.support.port.UnavailableSupportPaymentLookupAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Registers JDBC-backed support read ports when {@link NamedParameterJdbcTemplate} is available,
 * falling back to unavailable adapters only when no datasource/module adapter is present.
 */
@Configuration
public class SupportConfig {

  @Bean
  @ConditionalOnMissingBean(SupportPaymentLookupPort.class)
  public SupportPaymentLookupPort supportPaymentLookupPort(
      ObjectProvider<NamedParameterJdbcTemplate> jdbcTemplateProvider) {
    NamedParameterJdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    if (jdbcTemplate != null) {
      return new JdbcSupportPaymentLookupAdapter(jdbcTemplate);
    }
    return new UnavailableSupportPaymentLookupAdapter();
  }

  @Bean
  @ConditionalOnMissingBean(SupportBillerHistoryPort.class)
  public SupportBillerHistoryPort supportBillerHistoryPort(
      ObjectProvider<NamedParameterJdbcTemplate> jdbcTemplateProvider) {
    NamedParameterJdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    if (jdbcTemplate != null) {
      return new JdbcSupportBillerHistoryAdapter(jdbcTemplate);
    }
    return new UnavailableSupportBillerHistoryAdapter();
  }
}
