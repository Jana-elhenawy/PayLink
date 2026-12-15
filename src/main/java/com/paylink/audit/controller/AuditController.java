package com.paylink.audit.controller;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.service.AuditService;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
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
 * <p>Accessible only to {@link AccountRole#ADMIN} (pending team approval to add {@code FINANCE} to
 * {@link AccountRole}).
 */
@RestController
@RequestMapping("/api/audit")
@RequireRole({AccountRole.ADMIN})
public class AuditController {

  private final AuditService auditService;

  public AuditController(AuditService auditService) {
    this.auditService = auditService;
  }

  @GetMapping
  public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
      @RequestParam(required = false) String entityType,
      @RequestParam(required = false) String entityId,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return ResponseEntity.ok(auditService.search(entityType, entityId, action, from, to, pageable));
  }
}
