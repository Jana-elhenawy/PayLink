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
        .pathsToMatch("/api/accounts/**", "/api/admin/accounts/*/verify")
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
            "/api/wallets/{walletId}/transactions")
        .build();
  }

  @Bean
  public GroupedOpenApi topUpsApiGroup() {
    return GroupedOpenApi.builder()
        .group("Top-ups")
        .pathsToMatch("/api/wallets/me/top-ups/**", "/api/agent/top-ups/**")
        .build();
  }

  @Bean
  public GroupedOpenApi auditApiGroup() {
    return GroupedOpenApi.builder().group("Audit").pathsToMatch("/api/audit/**").build();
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
        .pathsToMatch("/api/support/notifications/**")
        .build();
  }
}
