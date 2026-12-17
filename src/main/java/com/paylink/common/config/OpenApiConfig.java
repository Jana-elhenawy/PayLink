package com.paylink.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI / Swagger configuration for PayLink REST APIs. */
@Configuration
public class OpenApiConfig {

  public static final String CALLER_ID_SECURITY_SCHEME = "CallerId";

  @Bean
  public OpenAPI payLinkOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("PayLink API")
                .version("v1")
                .description(
                    "PayLink REST API. Protected endpoints require the X-Caller-Id request header "
                        + "containing a valid caller account ID; the caller role is resolved server-side. "
                        + "Public/provider endpoints document their actual security behavior."))
        .components(
            new Components()
                .addSecuritySchemes(
                    CALLER_ID_SECURITY_SCHEME,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name("X-Caller-Id")
                        .description(
                            "Caller account ID. The server resolves the caller role; do not send role headers.")));
  }

  @Bean
  public GroupedOpenApi accountsApi() {
    return GroupedOpenApi.builder().group("Accounts").pathsToMatch("/api/v1/accounts/**", "/api/accounts/**").build();
  }

  @Bean
  public GroupedOpenApi walletsApi() {
    return GroupedOpenApi.builder().group("Wallets").pathsToMatch("/api/v1/wallets/**", "/api/wallets/**").build();
  }

  @Bean
  public GroupedOpenApi topUpsApi() {
    return GroupedOpenApi.builder()
        .group("Top-ups")
        .pathsToMatch("/api/v1/payments/**", "/api/v1/topups/**", "/api/v1/billers/**", "/mock/**")
        .build();
  }

  @Bean
  public GroupedOpenApi auditApi() {
    return GroupedOpenApi.builder().group("Audit").pathsToMatch("/api/audit/**", "/api/v1/audit/**").build();
  }

  @Bean
  public GroupedOpenApi adminApi() {
    return GroupedOpenApi.builder().group("Admin").pathsToMatch("/api/admin/**", "/api/v1/admin/**").build();
  }

  @Bean
  public GroupedOpenApi supportApi() {
    return GroupedOpenApi.builder().group("Support").pathsToMatch("/api/support/**").build();
  }

  @Bean
  public GroupedOpenApi notificationsApi() {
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
