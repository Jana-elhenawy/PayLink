package com.paylink.common.config;

import com.paylink.common.security.HeaderCurrentUserProvider;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger configuration for PayLink (Springdoc OpenAPI).
 *
 * <p>Documents the header-based {@code X-Caller-Id} authentication scheme and groups currently
 * implemented endpoints by module.
 */
@Configuration
public class OpenApiConfig {

  public static final String SECURITY_SCHEME_NAME = "CallerIdAuth";
  public static final String CALLER_ID_SECURITY_SCHEME = SECURITY_SCHEME_NAME;

  @Bean
  public OpenAPI payLinkOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("PayLink API")
                .description("Digital Payment and Wallet Management System")
                .version("1.0.0"))
        .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
        .components(
            new Components()
                .addSecuritySchemes(
                    SECURITY_SCHEME_NAME,
                    new SecurityScheme()
                        .name(HeaderCurrentUserProvider.CALLER_ID_HEADER)
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .description(
                            "Authenticated caller user ID resolved server-side from dbo.user_accounts.")));
  }

  @Bean
  public GroupedOpenApi accountsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Accounts")
        .pathsToMatch("/api/accounts/**", "/api/admin/accounts/*/verify", "/api/v1/accounts/**")
        .build();
  }

  @Bean
  public GroupedOpenApi walletsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Wallets")
        .pathsToMatch(
            "/api/wallets/me",
            "/api/wallets/me/transactions",
            "/api/wallets/{walletId}",
            "/api/wallets/{walletId}/transactions",
            "/api/v1/wallets/**")
        .build();
  }

  @Bean
  public GroupedOpenApi topUpsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Top-ups")
        .pathsToMatch("/api/wallets/me/top-ups/**", "/api/agent/top-ups/**", "/api/v1/topups/**")
        .build();
  }

  @Bean
  public GroupedOpenApi paymentsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Payments")
        .pathsToMatch("/api/v1/payments/**")
        .pathsToExclude("/api/v1/payments/*/refund")
        .build();
  }

  @Bean
  public GroupedOpenApi refundsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Refunds")
        .pathsToMatch("/api/v1/payments/*/refund")
        .build();
  }

  @Bean
  public GroupedOpenApi billersApiGroup() {
    return GroupedOpenApi.builder()
        .group("Billers")
        .pathsToMatch("/api/v1/billers/**", "/api/v1/admin/billers/**")
        .pathsToExclude("/api/v1/billers/callbacks/**")
        .build();
  }

  @Bean
  public GroupedOpenApi mockBillersApiGroup() {
    return GroupedOpenApi.builder().group("Mock Billers").pathsToMatch("/mock/**").build();
  }

  @Bean
  public GroupedOpenApi reconciliationsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Reconciliations")
        .pathsToMatch("/api/v1/reconciliations/**")
        .build();
  }

  @Bean
  public GroupedOpenApi auditApiGroup() {
    return GroupedOpenApi.builder()
        .group("Audit")
        .pathsToMatch("/api/audit/**", "/api/v1/audit/**")
        .build();
  }

  @Bean
  public GroupedOpenApi adminApiGroup() {
    return GroupedOpenApi.builder()
        .group("Admin")
        .pathsToMatch("/api/admin/accounts/*/block", "/api/admin/accounts/*/unblock")
        .build();
  }

  @Bean
  public GroupedOpenApi supportApiGroup() {
    return GroupedOpenApi.builder()
        .group("Support")
        .pathsToMatch("/api/support/payments/**")
        .build();
  }

  @Bean
  public GroupedOpenApi notificationsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Notifications")
        .pathsToMatch("/api/support/notifications/**", "/api/v1/notifications/**")
        .build();
  }

  @Bean
  public GroupedOpenApi providerCallbacksApi() {
    return GroupedOpenApi.builder()
        .group("Provider Callbacks")
        .pathsToMatch("/api/v1/billers/callbacks/**")
        .build();
  }

  @Bean
  public GroupedOpenApi allRestApi() {
    return GroupedOpenApi.builder().group("All REST APIs").pathsToMatch("/**").build();
  }
}
