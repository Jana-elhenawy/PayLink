package com.paylink.biller.catalog.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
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
}
