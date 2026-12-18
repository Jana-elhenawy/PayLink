package com.paylink.wallet.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.AccessDeniedException;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.wallet.dto.LedgerEntryResponse;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.service.WalletQueryService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(WalletController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class WalletControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private WalletQueryService walletQueryService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"SUPPORT", "ADMIN", "FINANCE"})
  void staffRolesAreDeniedWalletAccess(AccountRole role) throws Exception {
    UserAccount staff = mock(UserAccount.class);
    when(staff.getId()).thenReturn(90);
    when(staff.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(90)).thenReturn(Optional.of(staff));

    mockMvc
        .perform(get("/api/wallets/me").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "90"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(walletQueryService);
  }

  @Test
  void customerCanViewOwnWalletAndHistoryAndIsDeniedOtherWallet() throws Exception {
    UserAccount customer = mock(UserAccount.class);
    when(customer.getId()).thenReturn(1);
    when(customer.getAccountRole()).thenReturn(AccountRole.CUSTOMER);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(customer));

    when(walletQueryService.getMyBalances(any()))
        .thenReturn(
            new WalletBalanceResponse(
                10, "EGP", new BigDecimal("647.50"), new BigDecimal("352.50")));
    when(walletQueryService.getMyHistory(any(), any()))
        .thenReturn(
            new PageImpl<>(
                List.of(
                    new LedgerEntryResponse(
                        101,
                        "TOP_UP",
                        "CREDIT",
                        new BigDecimal("1000.00"),
                        "EGP",
                        null,
                        UUID.randomUUID(),
                        "Card top-up",
                        LocalDateTime.of(2026, 12, 17, 12, 0))),
                PageRequest.of(0, 20),
                1));
    when(walletQueryService.getWalletBalances(eq(99), any()))
        .thenThrow(new AccessDeniedException("Access denied to wallet"));

    mockMvc
        .perform(get("/api/wallets/me").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableBalance").value(647.50))
        .andExpect(jsonPath("$.heldBalance").value(352.50));

    mockMvc
        .perform(
            get("/api/wallets/me/transactions")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].entryType").value("TOP_UP"));

    mockMvc
        .perform(get("/api/wallets/99").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
  }
}
