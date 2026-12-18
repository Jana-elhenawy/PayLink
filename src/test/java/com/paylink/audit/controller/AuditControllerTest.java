package com.paylink.audit.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.service.AuditService;
import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

@WebMvcTest(AuditController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class AuditControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AuditService auditService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void returns401WhenUnauthenticated() throws Exception {
    mockMvc
        .perform(get("/api/audit"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(auditService);
    verifyNoInteractions(callerAccountRepository);
  }

  @Test
  void returns401WhenOnlyClientRoleHeaderIsSent() throws Exception {
    mockMvc
        .perform(get("/api/audit").header("X-User-Role", "ADMIN"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(auditService);
    verifyNoInteractions(callerAccountRepository);
  }

  @Test
  void returns401WhenCallerIdIsMalformedOrNonPositiveOrUnknown() throws Exception {
    mockMvc
        .perform(get("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "not-a-num"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(get("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "0"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    when(callerAccountRepository.findById(999)).thenReturn(Optional.empty());
    mockMvc
        .perform(get("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "999"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(auditService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "SUPPORT"})
  void returns403ForUnauthorizedRolesEvenWithSpoofedRoleHeader(AccountRole dbRole)
      throws Exception {
    UserAccount account = mockAccount(10, dbRole);
    when(callerAccountRepository.findById(10)).thenReturn(Optional.of(account));

    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "10")
                .header("X-User-Role", "ADMIN"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(auditService);
  }

  @Test
  void returns200ForAdminWithFilters() throws Exception {
    UserAccount admin = mockAccount(1, AccountRole.ADMIN);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(admin));

    Instant now = Instant.parse("2026-12-15T12:00:00Z");
    AuditLogResponse item =
        new AuditLogResponse(
            1,
            ActorType.USER,
            99,
            "admin#99",
            "CONFIG_UPDATED",
            "SYSTEM_CONFIG",
            "FEE",
            "Seasonal update",
            "2.00",
            "2.50",
            null,
            now);
    when(auditService.search(any(), any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1));

    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .param("entityType", "SYSTEM_CONFIG")
                .param("action", "CONFIG_UPDATED")
                .param("from", "2026-12-15T00:00:00Z")
                .param("to", "2026-12-16T00:00:00Z"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].action").value("CONFIG_UPDATED"))
        .andExpect(jsonPath("$.content[0].reason").value("Seasonal update"));

    verify(auditService)
        .search(
            eq("SYSTEM_CONFIG"),
            eq(null),
            eq("CONFIG_UPDATED"),
            eq(Instant.parse("2026-12-15T00:00:00Z")),
            eq(Instant.parse("2026-12-16T00:00:00Z")),
            any());
  }

  @Test
  void returns200ForFinanceReadOnly() throws Exception {
    UserAccount finance = mockAccount(2, AccountRole.FINANCE);
    when(callerAccountRepository.findById(2)).thenReturn(Optional.of(finance));
    when(auditService.search(any(), any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

    mockMvc
        .perform(get("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "2"))
        .andExpect(status().isOk());
  }

  @Test
  void writeMethodsAreNotSupportedOnAuditEndpoint() throws Exception {
    UserAccount admin = mockAccount(1, AccountRole.ADMIN);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(admin));

    mockMvc
        .perform(post("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isMethodNotAllowed());

    mockMvc
        .perform(put("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isMethodNotAllowed());

    mockMvc
        .perform(delete("/api/audit").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1"))
        .andExpect(status().isMethodNotAllowed());
  }

  @Test
  void returns400WhenDateRangeOrPaginationIsInvalid() throws Exception {
    UserAccount admin = mockAccount(1, AccountRole.ADMIN);
    when(callerAccountRepository.findById(1)).thenReturn(Optional.of(admin));

    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .param("from", "2026-12-16T00:00:00Z")
                .param("to", "2026-12-15T00:00:00Z"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_AUDIT_RECORD"));

    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .param("page", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_AUDIT_RECORD"));

    mockMvc
        .perform(
            get("/api/audit")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "1")
                .param("size", "101"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_AUDIT_RECORD"));

    verifyNoInteractions(auditService);
  }

  private static UserAccount mockAccount(Integer id, AccountRole role) {
    UserAccount account = mock(UserAccount.class);
    when(account.getId()).thenReturn(id);
    when(account.getAccountRole()).thenReturn(role);
    return account;
  }
}
