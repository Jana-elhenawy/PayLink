package com.paylink.support.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.dto.SupportStateTransitionDto;
import com.paylink.support.exception.PaymentNotFoundException;
import com.paylink.support.service.SupportPaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SupportPaymentController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
@ExtendWith(OutputCaptureExtension.class)
class SupportPaymentControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private SupportPaymentService supportPaymentService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void returns401WhenUnauthenticated() throws Exception {
    mockMvc
        .perform(get("/api/support/payments/PAY-100"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(supportPaymentService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "ADMIN", "FINANCE"})
  void returns403AndLogsDenialForNonSupportRolesOnLookup(AccountRole role, CapturedOutput output)
      throws Exception {
    UserAccount caller = mockAccount(20, role);
    when(callerAccountRepository.findById(20)).thenReturn(Optional.of(caller));

    mockMvc
        .perform(
            get("/api/support/payments/PAY-100")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    assertTrue(output.getAll().contains("ACCESS_DENIED"));
    assertTrue(output.getAll().contains("userId=20"));
    verifyNoInteractions(supportPaymentService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "ADMIN", "FINANCE"})
  void returns403ForNonSupportRolesOnSearch(AccountRole role) throws Exception {
    UserAccount caller = mockAccount(21, role);
    when(callerAccountRepository.findById(21)).thenReturn(Optional.of(caller));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "21")
                .param("status", "COMPLETED"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(supportPaymentService);
  }

  @Test
  void returns200WithFullHistoryForSupportRole() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));

    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T10:00:03Z");
    SupportPaymentHistoryResponse response =
        new SupportPaymentHistoryResponse(
            101,
            "PAY-101",
            42,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-999",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            new BigDecimal("352.50"),
            "REJECTED",
            "INSUFFICIENT_FUNDS",
            null,
            null,
            t1,
            t2,
            List.of(
                new SupportStateTransitionDto("INITIATED", "FUNDS_HELD", "HOLD", t1),
                new SupportStateTransitionDto("FUNDS_HELD", "REJECTED", "INSUFFICIENT_FUNDS", t2)),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    when(supportPaymentService.getPaymentHistory("PAY-101")).thenReturn(response);

    mockMvc
        .perform(
            get("/api/support/payments/PAY-101")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paymentReference").value("PAY-101"))
        .andExpect(jsonPath("$.state").value("REJECTED"))
        .andExpect(jsonPath("$.rejectionReason").value("INSUFFICIENT_FUNDS"))
        .andExpect(jsonPath("$.stateTransitions[0].toState").value("FUNDS_HELD"))
        .andExpect(jsonPath("$.stateTransitions[1].toState").value("REJECTED"));
  }

  @Test
  void returns404WhenPaymentNotFound() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));
    when(supportPaymentService.getPaymentHistory("PAY-MISSING"))
        .thenThrow(new PaymentNotFoundException("PAY-MISSING"));

    mockMvc
        .perform(
            get("/api/support/payments/PAY-MISSING")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
  }

  @Test
  void returns200ForSupportPagedSearch() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));

    Instant now = Instant.parse("2026-12-15T12:00:00Z");
    SupportPaymentSummaryDto item =
        new SupportPaymentSummaryDto(
            101,
            "PAY-101",
            42,
            "ELECTROCO",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            new BigDecimal("352.50"),
            "COMPLETED",
            null,
            null,
            now,
            now);
    when(supportPaymentService.searchPayments(any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("status", "COMPLETED")
                .param("userId", "42")
                .param("from", "2026-12-15T00:00:00Z")
                .param("to", "2026-12-16T00:00:00Z"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].paymentReference").value("PAY-101"))
        .andExpect(jsonPath("$.content[0].state").value("COMPLETED"));

    verify(supportPaymentService)
        .searchPayments(
            eq("COMPLETED"),
            eq(42),
            eq(Instant.parse("2026-12-15T00:00:00Z")),
            eq(Instant.parse("2026-12-16T00:00:00Z")),
            any());
  }

  @Test
  void returns400ForInvalidSearchParameters() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("userId", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("from", "2026-12-16T00:00:00Z")
                .param("to", "2026-12-15T00:00:00Z"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("page", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    mockMvc
        .perform(
            get("/api/support/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("size", "101"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

    verifyNoInteractions(supportPaymentService);
  }

  private static UserAccount mockAccount(Integer id, AccountRole role) {
    UserAccount account = mock(UserAccount.class);
    when(account.getId()).thenReturn(id);
    when(account.getAccountRole()).thenReturn(role);
    return account;
  }
}
