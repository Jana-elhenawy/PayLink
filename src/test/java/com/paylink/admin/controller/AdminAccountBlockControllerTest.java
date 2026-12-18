package com.paylink.admin.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.exception.AccountNotFoundException;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminAccountBlockController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
@ExtendWith(OutputCaptureExtension.class)
class AdminAccountBlockControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AccountBlockService accountBlockService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void returns401WhenUnauthenticated() throws Exception {
    mockMvc
        .perform(
            post("/api/admin/accounts/42/block")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fraud\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(accountBlockService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "ADMIN", "FINANCE"})
  void returns403ForNonSupportRoles(AccountRole role, CapturedOutput output) throws Exception {
    UserAccount caller = mockAccount(20, role);
    when(callerAccountRepository.findById(20)).thenReturn(Optional.of(caller));

    mockMvc
        .perform(
            post("/api/admin/accounts/42/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fraud\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            post("/api/admin/accounts/42/unblock")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Cleared\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    assertTrue(output.getAll().contains("ACCESS_DENIED"));
    assertTrue(output.getAll().contains("userId=20"));
    verifyNoInteractions(accountBlockService);
  }

  @Test
  void returns404WhenAccountNotFound() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));
    when(accountBlockService.block(eq(999), eq("Fraud"), any()))
        .thenThrow(new AccountNotFoundException(999));

    mockMvc
        .perform(
            post("/api/admin/accounts/999/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fraud\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
  }

  @Test
  void returns400WhenReasonIsMissingOrBlank() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));
    when(accountBlockService.block(eq(42), eq("   "), any()))
        .thenThrow(
            new com.paylink.admin.exception.InvalidAccountActionException("reason is required"));

    mockMvc
        .perform(
            post("/api/admin/accounts/42/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"   \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    verify(accountBlockService).block(eq(42), eq("   "), any());
  }

  @Test
  void supportCanBlockAndUnblockAccount() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));

    Instant now = Instant.parse("2026-12-15T12:00:00Z");
    when(accountBlockService.block(eq(42), eq("Fraud alert"), any()))
        .thenReturn(
            new AccountBlockResponse(
                42, true, true, "Fraud alert", now, "Account blocked successfully"));
    when(accountBlockService.unblock(eq(42), eq("Cleared"), any()))
        .thenReturn(
            new AccountBlockResponse(
                42, false, true, "Cleared", null, "Account unblocked successfully"));

    mockMvc
        .perform(
            post("/api/admin/accounts/42/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fraud alert\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blocked").value(true))
        .andExpect(jsonPath("$.changed").value(true));

    mockMvc
        .perform(
            post("/api/admin/accounts/42/unblock")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Cleared\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.blocked").value(false))
        .andExpect(jsonPath("$.changed").value(true));

    verify(accountBlockService).block(eq(42), eq("Fraud alert"), any());
    verify(accountBlockService).unblock(eq(42), eq("Cleared"), any());
  }

  private static UserAccount mockAccount(Integer id, AccountRole role) {
    UserAccount account = mock(UserAccount.class);
    when(account.getId()).thenReturn(id);
    when(account.getAccountRole()).thenReturn(role);
    return account;
  }
}
