package com.paylink.biller.catalog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.biller.exception.BillerCatalogException;
import com.paylink.common.exception.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class BillerCatalogControllerTest {

  @Mock private BillerCatalogService catalogService;

  private MockMvc customerMvc;
  private MockMvc adminMvc;

  @BeforeEach
  void setUp() {
    GlobalExceptionHandler advice = new GlobalExceptionHandler();
    customerMvc =
        MockMvcBuilders.standaloneSetup(new BillerCatalogController(catalogService))
            .setControllerAdvice(advice)
            .build();
    adminMvc =
        MockMvcBuilders.standaloneSetup(new BillerCatalogAdminController(catalogService))
            .setControllerAdvice(advice)
            .build();
  }

  @Test
  void listsActiveCatalogWithoutRoutingSecrets() throws Exception {
    when(catalogService.listActive())
        .thenReturn(
            List.of(
                new BillerCatalogResponse(
                    "ELECTRO",
                    "ElectroCo",
                    "UTILITY",
                    "ELECTROCO",
                    true,
                    List.of(
                        new BillerServiceCatalogResponse(
                            "ELECTRO",
                            "ElectroCo",
                            "UTILITY",
                            "ELECTRICITY",
                            "Electricity",
                            "UTILITY",
                            List.of("METER"),
                            new BigDecimal("10.00"),
                            new BigDecimal("500.00"),
                            true,
                            true)))));

    customerMvc
        .perform(get("/api/v1/billers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].billerCode").value("ELECTRO"))
        .andExpect(jsonPath("$[0].services[0].serviceCode").value("ELECTRICITY"))
        .andExpect(jsonPath("$[0].services[0].requiredFields[0]").value("METER"))
        .andExpect(jsonPath("$[0].credentialReference").doesNotExist());
  }

  @Test
  void getsSingleActiveService() throws Exception {
    when(catalogService.getActiveService("ELECTRO", "ELECTRICITY"))
        .thenReturn(
            new BillerServiceCatalogResponse(
                "ELECTRO",
                "ElectroCo",
                "UTILITY",
                "ELECTRICITY",
                "Electricity",
                "UTILITY",
                List.of("METER"),
                BigDecimal.TEN,
                new BigDecimal("500.00"),
                true,
                true));

    customerMvc
        .perform(get("/api/v1/billers/ELECTRO/services/ELECTRICITY"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billerCode").value("ELECTRO"))
        .andExpect(jsonPath("$.inquirySupported").value(true));
  }

  @Test
  void adminCreateRejectsInvalidRequestBeforeServiceCall() throws Exception {
    adminMvc
        .perform(
            post("/api/v1/admin/billers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"billerCode\":\"\",\"billerName\":\"Electro\",\"billerType\":\"UTILITY\",\"providerCode\":\"ELECTROCO\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("billerCode")));
  }

  @Test
  void createServiceNullAmountsReturnFieldValidationErrors() throws Exception {
    adminMvc
        .perform(
            post("/api/v1/admin/billers/ELECTRO/services")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"serviceCode\":\"ELECTRICITY\",\"serviceName\":\"Electricity\",\"serviceCategory\":\"UTILITY\",\"requiredFields\":[\"meter\"],\"minAmount\":null,\"maxAmount\":null,\"inquirySupported\":true}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("minAmount")))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("maxAmount")));
  }

  @Test
  void getsSingleActiveBillerAndMapsCatalogErrors() throws Exception {
    when(catalogService.getActiveBiller("ELECTRO"))
        .thenReturn(
            new BillerCatalogResponse(
                "ELECTRO", "ElectroCo", "UTILITY", "ELECTROCO", true, List.of()));
    when(catalogService.getActiveBiller("DISABLED"))
        .thenThrow(BillerCatalogException.disabled("DISABLED"));
    when(catalogService.getActiveBiller("MISSING"))
        .thenThrow(BillerCatalogException.notFound("MISSING"));

    customerMvc
        .perform(get("/api/v1/billers/ELECTRO"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billerCode").value("ELECTRO"))
        .andExpect(jsonPath("$.billerName").value("ElectroCo"));

    customerMvc
        .perform(get("/api/v1/billers/DISABLED"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BILLER_DISABLED"));

    customerMvc
        .perform(get("/api/v1/billers/MISSING"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BILLER_NOT_FOUND"));
  }

  @Test
  void adminCreateBillerAndUpdateBillerSucceedAndValidateProviderCode() throws Exception {
    when(catalogService.createBiller(any()))
        .thenReturn(
            new BillerCatalogResponse(
                "ELECTRO", "ElectroCo", "UTILITY", "ELECTROCO", true, List.of()));
    when(catalogService.updateBiller(eq("ELECTRO"), any()))
        .thenReturn(
            new BillerCatalogResponse(
                "ELECTRO", "ElectroCo Updated", "UTILITY", "ELECTROCO", true, List.of()));

    adminMvc
        .perform(
            post("/api/v1/admin/billers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "billerCode": "ELECTRO",
                      "billerName": "ElectroCo",
                      "billerType": "UTILITY",
                      "providerCode": "ELECTROCO"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.billerCode").value("ELECTRO"));

    adminMvc
        .perform(
            put("/api/v1/admin/billers/{billerCode}", "ELECTRO")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "billerName": "ElectroCo Updated",
                      "billerType": "UTILITY",
                      "providerCode": "ELECTROCO",
                      "active": true
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billerName").value("ElectroCo Updated"));

    adminMvc
        .perform(
            put("/api/v1/admin/billers/{billerCode}", "ELECTRO")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "billerName": "ElectroCo Updated",
                      "billerType": "UTILITY",
                      "providerCode": "bad-code",
                      "active": true
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(
            jsonPath("$.message").value(org.hamcrest.Matchers.containsString("providerCode")));
  }

  @Test
  void adminCreateAndUpdateServiceSucceed() throws Exception {
    BillerServiceCatalogResponse created =
        new BillerServiceCatalogResponse(
            "ELECTRO",
            "ElectroCo",
            "UTILITY",
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            List.of("METER"),
            new BigDecimal("10.00"),
            new BigDecimal("500.00"),
            true,
            true);
    when(catalogService.createService(eq("ELECTRO"), any())).thenReturn(created);
    when(catalogService.updateService(eq("ELECTRO"), eq("ELECTRICITY"), any())).thenReturn(created);

    adminMvc
        .perform(
            post("/api/v1/admin/billers/{billerCode}/services", "ELECTRO")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "serviceCode": "ELECTRICITY",
                      "serviceName": "Electricity",
                      "serviceCategory": "UTILITY",
                      "requiredFields": ["meter"],
                      "minAmount": 10.00,
                      "maxAmount": 500.00,
                      "inquirySupported": true
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.serviceCode").value("ELECTRICITY"));

    adminMvc
        .perform(
            put(
                    "/api/v1/admin/billers/{billerCode}/services/{serviceCode}",
                    "ELECTRO",
                    "ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "serviceName": "Electricity",
                      "serviceCategory": "UTILITY",
                      "requiredFields": ["meter"],
                      "minAmount": 10.00,
                      "maxAmount": 500.00,
                      "inquirySupported": true,
                      "active": true
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.serviceCode").value("ELECTRICITY"));
  }

  @Test
  void updateServiceNullAmountsReturnFieldValidationErrors() throws Exception {
    adminMvc
        .perform(
            put(
                    "/api/v1/admin/billers/{billerCode}/services/{serviceCode}",
                    "ELECTRO",
                    "ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "serviceName": "Electricity",
                      "serviceCategory": "UTILITY",
                      "requiredFields": ["account"],
                      "minAmount": null,
                      "maxAmount": null,
                      "inquirySupported": true,
                      "active": true
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("minAmount")))
        .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("maxAmount")));
  }
}
