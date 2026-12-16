package com.paylink.admin.config;

import com.paylink.admin.port.NoOpVelocityBlockClearAdapter;
import com.paylink.admin.port.VelocityBlockClearPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers fallback admin ports when payment fraud modules are absent. */
@Configuration
public class AdminConfig {

  @Bean
  @ConditionalOnMissingBean(VelocityBlockClearPort.class)
  public VelocityBlockClearPort fallbackVelocityBlockClearPort() {
    return new NoOpVelocityBlockClearAdapter();
  }
}
