package com.paylink.audit.controller;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.service.AuditService;
import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only REST boundary for querying audit logs (US-25, Section 9.3).
 *
 * <p>Accessible only to {@link AccountRole#ADMIN} and {@link AccountRole#FINANCE}.
 */
@RestController
@RequestMapping("/api/audit")
@RequireRole({AccountRole.ADMIN, AccountRole.FINANCE})
@Tag(
    name = "Audit",
    description = "Read-only audit log query endpoints; requires ADMIN or FINANCE role.")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class AuditController {

  private final AuditService auditService;

  public AuditController(AuditService auditService) {
    this.auditService = auditService;
  }

  @Operation(
      summary = "Search immutable audit logs",
      description =
          "Returns paginated audit log records filtered by entity type, entity ID, action, and time range. Requires ADMIN or FINANCE role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Paginated audit logs returned"),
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
        description = "ACCESS_DENIED — caller role is not ADMIN or FINANCE",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping
  public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
      @Parameter(description = "Optional entity type filter (e.g. WALLET, USER_ACCOUNT)")
          @RequestParam(required = false)
          String entityType,
      @Parameter(description = "Optional entity identifier filter") @RequestParam(required = false)
          String entityId,
      @Parameter(description = "Optional action filter") @RequestParam(required = false)
          String action,
      @Parameter(description = "Inclusive start timestamp (ISO-8601 UTC)")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @Parameter(description = "Inclusive end timestamp (ISO-8601 UTC)")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return ResponseEntity.ok(auditService.search(entityType, entityId, action, from, to, pageable));
  }
}
