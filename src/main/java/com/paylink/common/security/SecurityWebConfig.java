package com.paylink.common.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers {@link RoleAuthorizationInterceptor} with either a custom {@link CurrentUserProvider}
 * bean or the default {@link HeaderCurrentUserProvider}.
 */
@Configuration
public class SecurityWebConfig {

  @Bean
  public RoleAuthorizationInterceptor roleAuthorizationInterceptor(
      ObjectProvider<CurrentUserProvider> currentUserProvider,
      ObjectProvider<CallerAccountRepository> callerAccountRepository) {
    CurrentUserProvider provider =
        currentUserProvider.getIfUnique(
            () ->
                new HeaderCurrentUserProvider(
                    callerAccountRepository.getIfAvailable(
                        () -> {
                          throw new IllegalStateException(
                              "CallerAccountRepository bean is required when no custom CurrentUserProvider is defined");
                        })));
    return new RoleAuthorizationInterceptor(provider);
  }

  @Bean
  public WebMvcConfigurer securityInterceptorConfigurer(
      RoleAuthorizationInterceptor roleAuthorizationInterceptor) {
    return new WebMvcConfigurer() {
      @Override
      public void addInterceptors(InterceptorRegistry registry) {
        registry
            .addInterceptor(roleAuthorizationInterceptor)
            .excludePathPatterns("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");
      }
    };
  }
}
