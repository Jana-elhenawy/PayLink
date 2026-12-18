package com.paylink.common.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.admin.controller.AdminAccountBlockController;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.audit.controller.AuditController;
import com.paylink.audit.service.AuditService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.notification.controller.SupportNotificationController;
import com.paylink.notification.service.NotificationService;
import com.paylink.support.controller.SupportPaymentController;
import com.paylink.support.service.SupportPaymentService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies FINANCE read-only access to /api/audit and denial on non-FINANCE endpoints. */
@WebMvcTest({
  AuditController.class,
  AdminAccountBlockController.class,
  SupportPaymentController.class,
  SupportNotificationController.class
})
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class FinanceAuthorizationTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private CallerAccountRepository callerAccountRepository;
  @MockitoBean private AuditService auditService;
  @MockitoBean private AccountBlockService accountBlockService;
  @MockitoBean private SupportPaymentService supportPaymentService;
  @MockitoBean private NotificationService notificationService;

  @BeforeEach
  void setUpFinanceCaller() {
    UserAccount finance = mock(UserAccount.class);
    when(finance.getId()).thenReturn(50);
    when(finance.getAccountRole()).thenReturn(AccountRole.FINANCE);
    when(callerAccountRepository.findById(50)).thenReturn(Optional.of(finance));
  }

  @Test
  void financeCanReadAuditLogs() throws Exception {
    when(auditService.search(any(), any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

    mockMvc
        .perform(get("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "50"))
        .andExpect(status().isOk());
  }

  @Test
  void financeIsDeniedWriteAndNonFinanceEndpoints() throws Exception {
    mockMvc
        .perform(
            post("/api/admin/accounts/1/block")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "50")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"test\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            get("/api/support/payments/PAY-1")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "50"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            get("/api/support/notifications")
                .param("paymentReference", "PAY-1")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "50"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(accountBlockService, supportPaymentService, notificationService);
  }
}
