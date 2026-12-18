package com.paylink;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Verifies Springdoc OpenAPI JSON (/v3/api-docs), module groups, Swagger UI
 * (/swagger-ui/index.html), and that protected endpoints remain secured.
 */
@SpringBootTest(classes = PayLinkContextWiringTest.TestApp.class)
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  private static final Set<String> EXPECTED_DEFAULT_OPERATIONS =
      Set.of(
          "POST /api/accounts/register",
          "POST /api/admin/accounts/{userId}/verify",
          "GET /api/wallets/me",
          "GET /api/wallets/me/transactions",
          "GET /api/wallets/{walletId}",
          "GET /api/wallets/{walletId}/transactions",
          "POST /api/wallets/me/top-ups/card",
          "POST /api/agent/top-ups/cash",
          "POST /api/v1/payments/inquiries",
          "POST /api/v1/payments",
          "GET /api/v1/payments/{id}",
          "GET /api/v1/payments/reference/{reference}",
          "GET /api/v1/payments/{id}/status",
          "GET /api/v1/payments/reference/{reference}/status",
          "POST /api/v1/payments/{id}/refund",
          "GET /api/v1/billers",
          "GET /api/v1/billers/{billerCode}",
          "GET /api/v1/billers/{billerCode}/services/{serviceCode}",
          "POST /api/v1/admin/billers",
          "PUT /api/v1/admin/billers/{billerCode}",
          "POST /api/v1/admin/billers/{billerCode}/services",
          "PUT /api/v1/admin/billers/{billerCode}/services/{serviceCode}",
          "POST /api/v1/reconciliations/run",
          "GET /api/audit",
          "POST /api/admin/accounts/{userId}/block",
          "POST /api/admin/accounts/{userId}/unblock",
          "GET /api/support/payments/{reference}",
          "GET /api/support/payments/{reference}/history",
          "GET /api/support/payments",
          "GET /api/support/notifications");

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
        .andExpect(jsonPath("$.paths['/api/v1/admin/billers'].post").exists())
        .andExpect(jsonPath("$.paths['/mock/electroco/payment']").doesNotExist());

    mockMvc.perform(get("/v3/api-docs/Mock Billers")).andExpect(status().isOk());

    mockMvc.perform(get("/v3/api-docs/Provider Callbacks")).andExpect(status().isOk());

    mockMvc
        .perform(get("/v3/api-docs/All REST APIs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/payments'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v1/reconciliations/run'].post").exists());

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

  @Test
  void aggregateOpenApiCoversAllImplementedOperationsWithUniqueIdsSchemasAndSecurity()
      throws Exception {
    MvcResult result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
    JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());

    JsonNode paths = root.get("paths");
    assertNotNull(paths, "OpenAPI paths must exist");

    Set<String> documentedOperations = new HashSet<>();
    Set<String> operationIds = new HashSet<>();
    Set<String> httpMethods = Set.of("get", "post", "put", "delete", "patch");

    Iterator<Map.Entry<String, JsonNode>> pathIt = paths.fields();
    while (pathIt.hasNext()) {
      Map.Entry<String, JsonNode> pathEntry = pathIt.next();
      String path = pathEntry.getKey();
      Iterator<Map.Entry<String, JsonNode>> methodIt = pathEntry.getValue().fields();
      while (methodIt.hasNext()) {
        Map.Entry<String, JsonNode> opEntry = methodIt.next();
        String method = opEntry.getKey().toLowerCase();
        if (!httpMethods.contains(method)) {
          continue;
        }
        JsonNode op = opEntry.getValue();
        String signature = method.toUpperCase() + " " + path;
        documentedOperations.add(signature);

        String operationId = op.path("operationId").asText("");
        assertFalse(operationId.isBlank(), "Missing operationId for " + signature);
        assertTrue(operationIds.add(operationId), "Duplicate operationId: " + operationId);

        assertFalse(op.path("summary").asText("").isBlank(), "Missing summary for " + signature);
        assertFalse(
            op.path("description").asText("").isBlank(), "Missing description for " + signature);
      }
    }

    assertTrue(
        documentedOperations.size() >= 20,
        "Expected at least 20 documented operations, found " + documentedOperations.size());
    assertEquals(
        EXPECTED_DEFAULT_OPERATIONS,
        documentedOperations,
        "Documented operations must match actual default-profile controller inventory");

    // Verify public registration clears global CallerIdAuth security
    JsonNode registerSecurity = paths.path("/api/accounts/register").path("post").path("security");
    assertTrue(
        registerSecurity.isArray() && registerSecurity.isEmpty(),
        "Public registration must declare empty security []");

    // Verify protected endpoints document 401 and 403 responses
    for (String protectedOp :
        Set.of(
            "POST /api/v1/payments",
            "POST /api/v1/payments/{id}/refund",
            "GET /api/v1/billers",
            "POST /api/v1/admin/billers",
            "POST /api/v1/reconciliations/run")) {
      String[] parts = protectedOp.split(" ", 2);
      JsonNode responses = paths.path(parts[1]).path(parts[0].toLowerCase()).path("responses");
      assertTrue(responses.has("401"), protectedOp + " must document 401");
      assertTrue(responses.has("403"), protectedOp + " must document 403");
    }

    // Verify core request/response schemas exist
    JsonNode schemas = root.path("components").path("schemas");
    for (String schema :
        Set.of(
            "ApiErrorResponse",
            "CreatePaymentRequest",
            "PaymentResponse",
            "RefundResponse",
            "BillerCatalogResponse",
            "ReconciliationRunResponse")) {
      assertTrue(schemas.has(schema), "Missing OpenAPI schema: " + schema);
    }
  }
}
