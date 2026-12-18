package com.paylink.support.controller;

import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.exception.InvalidSupportQueryException;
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
@Tag(
    name = "Support Payments",
    description = "Read-only support payment search and history endpoints (US-20).")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class SupportPaymentController {

  private final SupportPaymentService supportPaymentService;

  public SupportPaymentController(SupportPaymentService supportPaymentService) {
    this.supportPaymentService = supportPaymentService;
  }

  @Operation(
      summary = "Get full payment history by reference",
      description =
          "Returns payment summary, state transitions, biller responses, callbacks, retries, and linked ledger entries. Requires SUPPORT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment history returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "PAYMENT_NOT_FOUND — payment reference not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping({"/{reference}", "/{reference}/history"})
  public ResponseEntity<SupportPaymentHistoryResponse> getPaymentByReference(
      @Parameter(description = "Unique payment reference", required = true) @PathVariable
          String reference) {
    return ResponseEntity.ok(supportPaymentService.getPaymentHistory(reference));
  }

  @Operation(
      summary = "Search payments",
      description =
          "Returns paginated payment summaries filtered by status, user ID, and time range. Requires SUPPORT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Paginated payment summaries returned"),
    @ApiResponse(
        responseCode = "400",
        description = "INVALID_INPUT — invalid query parameter",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping
  public ResponseEntity<Page<SupportPaymentSummaryDto>> searchPayments(
      @Parameter(description = "Optional payment status filter") @RequestParam(required = false)
          String status,
      @Parameter(description = "Optional customer user ID filter") @RequestParam(required = false)
          Integer userId,
      @Parameter(description = "Inclusive start timestamp (ISO-8601 UTC)")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @Parameter(description = "Inclusive end timestamp (ISO-8601 UTC)")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @Parameter(description = "Zero-based page index (>= 0)") @RequestParam(required = false)
          Integer page,
      @Parameter(description = "Page size (1..100)") @RequestParam(required = false) Integer size,
      @Parameter(hidden = true)
          @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    if (userId != null && userId <= 0) {
      throw new InvalidSupportQueryException("userId must be positive");
    }
    if (from != null && to != null && from.isAfter(to)) {
      throw new InvalidSupportQueryException("'from' must not be after 'to'");
    }
    if (page != null && page < 0) {
      throw new InvalidSupportQueryException("page must be >= 0");
    }
    if (size != null && (size < 1 || size > 100)) {
      throw new InvalidSupportQueryException("size must be between 1 and 100");
    }

    return ResponseEntity.ok(
        supportPaymentService.searchPayments(status, userId, from, to, pageable));
  }
}
