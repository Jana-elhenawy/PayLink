package com.paylink.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.service.AccountService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AccountController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class AccountControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AccountService accountService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void registerCustomerIsPublicAndNeverExposesPassword() throws Exception {
    when(accountService.registerCustomer(any()))
        .thenReturn(
            new AccountResponse(
                1,
                10,
                "Ali Hassan",
                "01012345678",
                AccountRole.CUSTOMER,
                VerificationLevel.BASIC,
                new BigDecimal("0.00"),
                new BigDecimal("0.00")));

    mockMvc
        .perform(
            post("/api/accounts/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"fullName":"Ali Hassan","mobileNumber":"01012345678","password":"SecretPassword1"}
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.userId").value(1))
        .andExpect(jsonPath("$.verificationLevel").value("BASIC"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "SUPPORT", "FINANCE"})
  void upgradeVerificationDeniesNonAdminRoles(AccountRole role) throws Exception {
    UserAccount caller = mock(UserAccount.class);
    when(caller.getId()).thenReturn(20);
    when(caller.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(20)).thenReturn(Optional.of(caller));

    mockMvc
        .perform(
            post("/api/admin/accounts/5/verify")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"KYC verified\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(accountService);
  }

  @Test
  void upgradeVerificationAllowsAdmin() throws Exception {
    UserAccount admin = mock(UserAccount.class);
    when(admin.getId()).thenReturn(1);
    when(admin.getAccountRole()).thenReturn(AccountRole.ADMIN);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(admin));
    when(accountService.upgradeToVerified(eq(5), eq("KYC verified"), any()))
        .thenReturn(
            new AccountResponse(
                5,
                15,
                "Ali Hassan",
                "01012345678",
                AccountRole.CUSTOMER,
                VerificationLevel.VERIFIED,
                null,
                null));

    mockMvc
        .perform(
            post("/api/admin/accounts/5/verify")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"KYC verified\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verificationLevel").value("VERIFIED"));
  }
}
