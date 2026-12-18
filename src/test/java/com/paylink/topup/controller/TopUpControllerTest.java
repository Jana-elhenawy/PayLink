package com.paylink.topup.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.topup.model.TopUpMethod;
import com.paylink.topup.model.TopUpStatus;
import com.paylink.topup.service.TopUpService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TopUpController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class TopUpControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private TopUpService topUpService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void customerCanTopUpOwnWalletByCard() throws Exception {
    UserAccount customer = mock(UserAccount.class);
    when(customer.getId()).thenReturn(1);
    when(customer.getAccountRole()).thenReturn(AccountRole.CUSTOMER);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(customer));

    when(topUpService.topUpByCard(any(), any(), eq("idem-1")))
        .thenReturn(
            new TopUpResponse(
                100,
                10,
                TopUpMethod.CARD,
                new BigDecimal("250.00"),
                "EGP",
                TopUpStatus.APPROVED,
                UUID.randomUUID(),
                new BigDecimal("250.00"),
                LocalDateTime.now()));

    mockMvc
        .perform(
            post("/api/wallets/me/top-ups/card")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .header("Idempotency-Key", "idem-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":250.00,\"cardToken\":\"tok_ok\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.availableBalance").value(250.00));
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "SUPPORT", "ADMIN", "FINANCE"})
  void nonAgentRolesAreDeniedCashTopUp(AccountRole role) throws Exception {
    UserAccount caller = mock(UserAccount.class);
    when(caller.getId()).thenReturn(15);
    when(caller.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(15)).thenReturn(Optional.of(caller));

    mockMvc
        .perform(
            post("/api/agent/top-ups/cash")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "15")
                .header("Idempotency-Key", "cash-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerUserId\":1,\"amount\":500.00}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(topUpService);
  }
}
