package com.paylink.notification.controller;

import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.notification.dto.NotificationResponse;
import com.paylink.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Support Notifications", description = "Support-only notification delivery status lookup.")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class SupportNotificationController {

  private final NotificationService notificationService;

  public SupportNotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @Operation(summary = "List notifications for a payment", description = "Returns delivery statuses by payment reference; requires SUPPORT role.")
  @ApiResponses({@ApiResponse(responseCode = "200", description = "Notification records returned"),
      @ApiResponse(responseCode = "401", description = "Caller ID missing or invalid", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @ApiResponse(responseCode = "403", description = "SUPPORT role required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))})
  @GetMapping
  public ResponseEntity<List<NotificationResponse>> getByPaymentReference(
      @Parameter(description = "Payment reference", required = true) @RequestParam String paymentReference) {
    return ResponseEntity.ok(notificationService.getByPaymentReference(paymentReference));
  }
}
