package com.paylink.payment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
import com.paylink.payment.dto.RefundResponse;
import com.paylink.payment.exception.InvalidPaymentStateTransitionException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.refund.RefundService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** TDD Red Phase: POST /api/v1/payments/{id}/refund contract, 409 mapping, and role guard. */
@WebMvcTest(RefundController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class RefundControllerTest {

  private static final int SUPPORT_USER_ID = 30;

  @Autowired private MockMvc mockMvc;

  @MockitoBean private RefundService refundService;
  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @BeforeEach
  void setUpSupportCaller() {
    mockCaller(SUPPORT_USER_ID, AccountRole.SUPPORT);
  }

  private void mockCaller(int id, AccountRole role) {
    UserAccount caller = mock(UserAccount.class);
    when(caller.getId()).thenReturn(id);
    when(caller.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(id)).thenReturn(Optional.of(caller));
  }

  @Test
  @DisplayName("POST /api/v1/payments/{id}/refund returns the refunded payment")
  void shouldRefundFailedPayment() throws Exception {
    when(refundService.refundPayment(eq(701), eq("Biller definitively refused")))
        .thenReturn(
            new RefundResponse(
                701,
                "PAY-REF-701",
                PaymentStatus.REFUNDED,
                new BigDecimal("122.50"),
                "Biller definitively refused",
                Instant.parse("2026-12-15T12:00:00Z")));

    mockMvc
        .perform(
            post("/api/v1/payments/701/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, SUPPORT_USER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"reason": "Biller definitively refused"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paymentId").value(701))
        .andExpect(jsonPath("$.paymentReference").value("PAY-REF-701"))
        .andExpect(jsonPath("$.status").value("REFUNDED"))
        .andExpect(jsonPath("$.refundedAmount").value(122.50))
        .andExpect(jsonPath("$.reason").value("Biller definitively refused"));
  }

  @Test
  @DisplayName("Refunding an UNKNOWN payment maps to HTTP 409 INVALID_STATE_TRANSITION")
  void shouldMapUnknownRefundTo409() throws Exception {
    when(refundService.refundPayment(eq(703), any()))
        .thenThrow(
            new InvalidPaymentStateTransitionException(
                PaymentStatus.UNKNOWN, PaymentStatus.REFUNDED));

    mockMvc
        .perform(
            post("/api/v1/payments/703/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, SUPPORT_USER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"))
        .andExpect(jsonPath("$.status").value(409));
  }

  @Test
  @DisplayName("Refunding a COMPLETED payment maps to HTTP 409 INVALID_STATE_TRANSITION")
  void shouldMapCompletedRefundTo409() throws Exception {
    when(refundService.refundPayment(eq(704), any()))
        .thenThrow(
            new InvalidPaymentStateTransitionException(
                PaymentStatus.COMPLETED, PaymentStatus.REFUNDED));

    mockMvc
        .perform(
            post("/api/v1/payments/704/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, SUPPORT_USER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"not allowed\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
  }

  @Test
  @DisplayName("A refund request without a reason is accepted")
  void shouldAcceptRefundWithoutReason() throws Exception {
    when(refundService.refundPayment(eq(706), isNull()))
        .thenReturn(
            new RefundResponse(
                706,
                "PAY-REF-706",
                PaymentStatus.REFUNDED,
                new BigDecimal("122.50"),
                "Refund requested by operator",
                Instant.parse("2026-12-15T12:00:00Z")));

    mockMvc
        .perform(
            post("/api/v1/payments/706/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, SUPPORT_USER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUNDED"));
  }

  @Test
  @DisplayName("Refunding a missing payment maps to HTTP 404")
  void shouldMapMissingPaymentTo404() throws Exception {
    when(refundService.refundPayment(eq(999), any()))
        .thenThrow(new PaymentNotFoundException("999"));

    mockMvc
        .perform(
            post("/api/v1/payments/999/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, SUPPORT_USER_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
  }

  @Test
  @DisplayName("Unauthenticated refund request returns 401 AUTHENTICATION_REQUIRED")
  void shouldRejectUnauthenticatedRefund() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/payments/701/refund")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    verifyNoInteractions(refundService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "FINANCE"})
  @DisplayName("Unauthorized roles cannot refund payments (403 ACCESS_DENIED)")
  void shouldRejectUnauthorizedRoles(AccountRole role) throws Exception {
    mockCaller(99, role);
    mockMvc
        .perform(
            post("/api/v1/payments/701/refund")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 99)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(refundService);
  }
}
