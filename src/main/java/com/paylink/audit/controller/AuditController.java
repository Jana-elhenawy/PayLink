package com.paylink.audit.controller;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.service.AuditService;
import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import java.time.Instant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * <p>Accessible only to {@link AccountRole#ADMIN} (pending team approval to add {@code FINANCE} to
 * {@link AccountRole}).
 */
@RestController
@RequestMapping("/api/audit")
@RequireRole({AccountRole.ADMIN})
@Tag(name = "Audit", description = "Read-only audit log search; requires ADMIN role.")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class AuditController {

  private final AuditService auditService;

  public AuditController(AuditService auditService) {
    this.auditService = auditService;
  }

  @Operation(summary = "Search audit logs", description = "Searches audit records by optional entity, action, and occurrence-time filters. Results are paginated and sorted by occurredAt descending by default. Requires ADMIN role.")
  @ApiResponses({@ApiResponse(responseCode = "200", description = "Audit page returned"), @ApiResponse(responseCode = "400", description = "Invalid query parameter", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "401", description = "Caller ID missing or invalid", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "403", description = "ADMIN role required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))})
  @GetMapping
  public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
      @Parameter(description = "Audit entity type") @RequestParam(required = false) String entityType,
      @Parameter(description = "Audit entity identifier") @RequestParam(required = false) String entityId,
      @Parameter(description = "Audit action") @RequestParam(required = false) String action,
      @Parameter(description = "Inclusive lower occurrence time, ISO-8601") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @Parameter(description = "Inclusive upper occurrence time, ISO-8601") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return ResponseEntity.ok(auditService.search(entityType, entityId, action, from, to, pageable));
  }
}
