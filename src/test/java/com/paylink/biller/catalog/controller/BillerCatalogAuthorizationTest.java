package com.paylink.biller.catalog.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BillerCatalogController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class BillerCatalogAuthorizationTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private BillerCatalogService catalogService;
  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void rejectsUnauthenticatedBillerCatalogRequests() throws Exception {
    mockMvc
        .perform(get("/api/v1/billers"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    verifyNoInteractions(catalogService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"SUPPORT", "ADMIN", "FINANCE"})
  void rejectsNonCustomerOrAgentRoles(AccountRole role) throws Exception {
    mockCaller(88, role);
    mockMvc
        .perform(get("/api/v1/billers").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 88))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(catalogService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT"})
  void allowsCustomerAndAgentRoles(AccountRole role) throws Exception {
    mockCaller(77, role);
    when(catalogService.listActive()).thenReturn(List.of());
    mockMvc
        .perform(get("/api/v1/billers").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isOk());
  }

  private void mockCaller(int id, AccountRole role) {
    UserAccount caller = mock(UserAccount.class);
    when(caller.getId()).thenReturn(id);
    when(caller.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(id)).thenReturn(Optional.of(caller));
  }
}
