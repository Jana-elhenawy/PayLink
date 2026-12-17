package com.paylink.admin.config;

import com.paylink.admin.adapter.JdbcVelocityBlockClearAdapter;
import com.paylink.admin.port.NoOpVelocityBlockClearAdapter;
import com.paylink.admin.port.VelocityBlockClearPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Registers JDBC-backed admin ports when {@link NamedParameterJdbcTemplate} is available, falling
 * back to no-op adapters only when no datasource/module adapter is present.
 */
@Configuration
public class AdminConfig {

  @Bean
  @ConditionalOnMissingBean(VelocityBlockClearPort.class)
  public VelocityBlockClearPort velocityBlockClearPort(
      ObjectProvider<NamedParameterJdbcTemplate> jdbcTemplateProvider) {
    NamedParameterJdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    if (jdbcTemplate != null) {
      return new JdbcVelocityBlockClearAdapter(jdbcTemplate);
    }
    return new NoOpVelocityBlockClearAdapter();
  }
}
