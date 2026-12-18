package com.paylink.notification.controller;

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
import com.paylink.notification.dto.NotificationAttemptResponse;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.exception.InvalidNotificationRequestException;
import com.paylink.notification.model.NotificationAttemptResult;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import com.paylink.notification.service.NotificationService;
import java.time.Instant;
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

@WebMvcTest(SupportNotificationController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class SupportNotificationControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private NotificationService notificationService;

  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @Test
  void returns401WhenUnauthenticated() throws Exception {
    mockMvc
        .perform(get("/api/support/notifications").param("paymentReference", "PAY-1"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    verifyNoInteractions(notificationService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"CUSTOMER", "AGENT", "ADMIN", "FINANCE"})
  void returns403ForNonSupportRoles(AccountRole role) throws Exception {
    UserAccount account = mockAccount(20, role);
    when(callerAccountRepository.findById(20)).thenReturn(Optional.of(account));

    mockMvc
        .perform(
            get("/api/support/notifications")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "20")
                .param("paymentReference", "PAY-1"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    verifyNoInteractions(notificationService);
  }

  @Test
  void returns200ForSupportWithPerChannelStatuses() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));

    Instant now = Instant.parse("2026-12-15T12:00:00Z");
    NotificationResponse sms =
        new NotificationResponse(
            1,
            "PAY-500",
            5,
            NotificationChannel.SMS,
            "PAYMENT_COMPLETED",
            NotificationStatus.UNDELIVERED,
            4,
            null,
            "SMS provider unavailable",
            now,
            List.of(
                new NotificationAttemptResponse(
                    1, 1, now, NotificationAttemptResult.FAILED, "SMS provider unavailable")));
    NotificationResponse push =
        new NotificationResponse(
            2,
            "PAY-500",
            5,
            NotificationChannel.PUSH,
            "PAYMENT_COMPLETED",
            NotificationStatus.DELIVERED,
            1,
            null,
            null,
            now,
            List.of(
                new NotificationAttemptResponse(
                    2, 1, now, NotificationAttemptResult.SUCCESS, null)));

    when(notificationService.getByPaymentReference("PAY-500")).thenReturn(List.of(sms, push));

    mockMvc
        .perform(
            get("/api/support/notifications")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("paymentReference", "PAY-500"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].channel").value("SMS"))
        .andExpect(jsonPath("$[0].status").value("UNDELIVERED"))
        .andExpect(jsonPath("$[0].attempts").value(4))
        .andExpect(jsonPath("$[1].channel").value("PUSH"))
        .andExpect(jsonPath("$[1].status").value("DELIVERED"));

    verify(notificationService).getByPaymentReference("PAY-500");
  }

  @Test
  void returns400WhenPaymentReferenceIsBlank() throws Exception {
    UserAccount support = mockAccount(30, AccountRole.SUPPORT);
    when(callerAccountRepository.findById(30)).thenReturn(Optional.of(support));
    when(notificationService.getByPaymentReference(" "))
        .thenThrow(new InvalidNotificationRequestException("paymentReference must not be blank"));

    mockMvc
        .perform(
            get("/api/support/notifications")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, "30")
                .param("paymentReference", " "))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_REQUEST"));
  }

  private static UserAccount mockAccount(Integer id, AccountRole role) {
    UserAccount account = mock(UserAccount.class);
    when(account.getId()).thenReturn(id);
    when(account.getAccountRole()).thenReturn(role);
    return account;
  }
}
