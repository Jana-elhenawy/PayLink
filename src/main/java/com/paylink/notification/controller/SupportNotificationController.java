package com.paylink.notification.controller;

import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.service.NotificationService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Support-only REST endpoint for inspecting per-channel notification delivery statuses (US-23,
 * AC-23.2, Section 9.3).
 */
@RestController
@RequestMapping("/api/support/notifications")
@RequireRole({AccountRole.SUPPORT})
public class SupportNotificationController {

  private final NotificationService notificationService;

  public SupportNotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @GetMapping
  public ResponseEntity<List<NotificationResponse>> getByPaymentReference(
      @RequestParam String paymentReference) {
    return ResponseEntity.ok(notificationService.getByPaymentReference(paymentReference));
  }
}
