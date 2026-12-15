package com.paylink.support.controller;

import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.support.dto.SupportPaymentHistoryResponse;
import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.service.SupportPaymentService;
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
public class SupportPaymentController {

  private final SupportPaymentService supportPaymentService;

  public SupportPaymentController(SupportPaymentService supportPaymentService) {
    this.supportPaymentService = supportPaymentService;
  }

  @GetMapping("/{reference}")
  public ResponseEntity<SupportPaymentHistoryResponse> getPaymentByReference(
      @PathVariable String reference) {
    return ResponseEntity.ok(supportPaymentService.getPaymentHistory(reference));
  }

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
