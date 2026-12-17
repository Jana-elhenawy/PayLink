package com.paylink.support.controller;

import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.support.service.SupportPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only support REST API for payment search and full payment history (US-20, Section 9.3).
 *
 * <p>Accessible only to {@link AccountRole#SUPPORT}; all access denials are logged by {@link
 * com.paylink.common.security.RoleAuthorizationInterceptor} (NFR-09.8).
 */
@RestController
@RequestMapping("/api/support/payments")
@RequireRole({AccountRole.SUPPORT})
@Tag(name = "Support Payments", description = "Read-only support payment search and history (SUPPORT role).")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class SupportPaymentController {

  private final SupportPaymentService supportPaymentService;

  public SupportPaymentController(SupportPaymentService supportPaymentService) {
    this.supportPaymentService = supportPaymentService;
  }

  @Operation(summary = "Get full payment history", description = "Returns full read-only payment history for support by payment reference. Requires SUPPORT role.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment history found"),
    @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(responseCode = "403", description = "Access denied (SUPPORT role required)", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(responseCode = "404", description = "Payment not found", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{reference}")
  public ResponseEntity<SupportPaymentHistoryResponse> getPaymentByReference(
      @Parameter(description = "Payment reference", required = true) @PathVariable String reference) {
    return ResponseEntity.ok(supportPaymentService.getPaymentHistory(reference));
  }

  @Operation(summary = "Search payments", description = "Searches payments for support using optional filters. Requires SUPPORT role.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Search results returned"),
    @ApiResponse(responseCode = "400", description = "Invalid request parameters", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(responseCode = "403", description = "Access denied (SUPPORT role required)", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping
  public ResponseEntity<Page<SupportPaymentSummaryDto>> searchPayments(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Integer userId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return ResponseEntity.ok(
        supportPaymentService.searchPayments(status, userId, from, to, pageable));
  }
}
