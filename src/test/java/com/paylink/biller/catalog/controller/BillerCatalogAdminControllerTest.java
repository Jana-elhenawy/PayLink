package com.paylink.biller.catalog.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies that every biller catalog administration route requires the ADMIN role. */
@WebMvcTest(BillerCatalogAdminController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class BillerCatalogAdminControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private BillerCatalogService catalogService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void returns401ForUnauthenticatedRequestsToEveryAdminEndpoint() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/billers").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            put("/api/v1/admin/billers/POWER")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            post("/api/v1/admin/billers/POWER/services")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            put("/api/v1/admin/billers/POWER/services/ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(catalogService);
  }

  @Test
  void returns403ForAuthenticatedNonAdminRequestsToEveryAdminEndpoint() throws Exception {
    UserAccount customer = mock(UserAccount.class);
    when(customer.getId()).thenReturn(20);
    when(customer.getAccountRole()).thenReturn(AccountRole.CUSTOMER);
    when(callerAccountRepository.findById(20)).thenReturn(Optional.of(customer));

    mockMvc
        .perform(
            post("/api/v1/admin/billers")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            put("/api/v1/admin/billers/POWER")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            post("/api/v1/admin/billers/POWER/services")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            put("/api/v1/admin/billers/POWER/services/ELECTRICITY")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(catalogService);
  }
}
