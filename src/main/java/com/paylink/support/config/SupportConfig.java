package com.paylink.support.config;

import com.paylink.support.port.SupportBillerHistoryPort;
import com.paylink.support.port.SupportPaymentLookupPort;
import com.paylink.support.port.UnavailableSupportBillerHistoryAdapter;
import com.paylink.support.port.UnavailableSupportPaymentLookupAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers fallback support read ports when payment/biller modules are absent. */
@Configuration
public class SupportConfig {

  @Bean
  @ConditionalOnMissingBean(SupportPaymentLookupPort.class)
  public SupportPaymentLookupPort fallbackSupportPaymentLookupPort() {
    return new UnavailableSupportPaymentLookupAdapter();
  }

  @Bean
  @ConditionalOnMissingBean(SupportBillerHistoryPort.class)
  public SupportBillerHistoryPort fallbackSupportBillerHistoryPort() {
    return new UnavailableSupportBillerHistoryAdapter();
  }
}
