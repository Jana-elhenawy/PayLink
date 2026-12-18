package com.paylink;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies Springdoc OpenAPI JSON (/v3/api-docs), module groups, Swagger UI
 * (/swagger-ui/index.html), and that protected endpoints remain secured.
 */
@SpringBootTest(classes = PayLinkContextWiringTest.TestApp.class)
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void openApiDocsReturnMetadataSecuritySchemeAndAllExistingPaths() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("PayLink API"))
        .andExpect(
            jsonPath("$.info.description").value("Digital Payment and Wallet Management System"))
        .andExpect(jsonPath("$.info.version").value("1.0.0"))
        .andExpect(jsonPath("$.components.securitySchemes.CallerIdAuth.type").value("apiKey"))
        .andExpect(jsonPath("$.components.securitySchemes.CallerIdAuth.in").value("header"))
        .andExpect(jsonPath("$.components.securitySchemes.CallerIdAuth.name").value("X-Caller-Id"))
        .andExpect(jsonPath("$.paths['/api/accounts/register'].post").exists())
        .andExpect(jsonPath("$.paths['/api/admin/accounts/{userId}/verify'].post").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/me'].get").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/me/transactions'].get").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/{walletId}'].get").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/{walletId}/transactions'].get").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/me/top-ups/card'].post").exists())
        .andExpect(jsonPath("$.paths['/api/agent/top-ups/cash'].post").exists())
        .andExpect(jsonPath("$.paths['/api/audit'].get").exists())
        .andExpect(jsonPath("$.paths['/api/admin/accounts/{userId}/block'].post").exists())
        .andExpect(jsonPath("$.paths['/api/admin/accounts/{userId}/unblock'].post").exists())
        .andExpect(jsonPath("$.paths['/api/support/payments/{reference}'].get").exists())
        .andExpect(jsonPath("$.paths['/api/support/payments'].get").exists())
        .andExpect(jsonPath("$.paths['/api/support/notifications'].get").exists());
  }

  @Test
  void moduleGroupsExposeExpectedPaths() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs/Accounts"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/accounts/register'].post").exists())
        .andExpect(jsonPath("$.paths['/api/admin/accounts/{userId}/verify'].post").exists());

    mockMvc
        .perform(get("/v3/api-docs/Wallets"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/wallets/me'].get").exists())
        .andExpect(jsonPath("$.paths['/api/wallets/me/transactions'].get").exists());

    mockMvc
        .perform(get("/v3/api-docs/Top-ups"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/wallets/me/top-ups/card'].post").exists())
        .andExpect(jsonPath("$.paths['/api/agent/top-ups/cash'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v1/payments']").doesNotExist());

    mockMvc
        .perform(get("/v3/api-docs/Payments"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/payments'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v1/payments/inquiries'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v1/payments/{id}/refund']").doesNotExist());

    mockMvc
        .perform(get("/v3/api-docs/Refunds"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/payments/{id}/refund'].post").exists());

    mockMvc
        .perform(get("/v3/api-docs/Billers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/billers'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/billers'].post").exists());

    mockMvc
        .perform(get("/v3/api-docs/Reconciliations"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/reconciliations/run'].post").exists());

    mockMvc
        .perform(get("/v3/api-docs/Audit"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/audit'].get").exists());

    mockMvc
        .perform(get("/v3/api-docs/Admin"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/admin/accounts/{userId}/block'].post").exists());

    mockMvc
        .perform(get("/v3/api-docs/Support"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/support/payments'].get").exists());

    mockMvc
        .perform(get("/v3/api-docs/Notifications"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/support/notifications'].get").exists());
  }

  @Test
  void swaggerUiLoadsAndProtectedEndpointsRemainSecured() throws Exception {
    mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());

    mockMvc
        .perform(get("/api/audit"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("innerHTML"))));

    mockMvc
        .perform(get("/non-existent-endpoint"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
  }
}
