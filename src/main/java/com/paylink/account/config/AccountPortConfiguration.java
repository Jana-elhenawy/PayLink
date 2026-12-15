package com.paylink.account.config;

import com.paylink.account.model.AccountProfile;
import com.paylink.account.port.AccountProfilePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a safe fallback account profile until the Account/Administration module is wired in.
 *
 * <p>The fallback treats every user as an unblocked BASIC account.
 */
@Configuration
public class AccountPortConfiguration {

  @Bean
  @ConditionalOnMissingBean(AccountProfilePort.class)
  AccountProfilePort fallbackAccountProfilePort() {
    return userId -> AccountProfile.activeBasic();
  }
}
