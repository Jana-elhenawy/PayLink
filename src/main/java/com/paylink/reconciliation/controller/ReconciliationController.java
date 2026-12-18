package com.paylink.reconciliation.controller;

import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.reconciliation.dto.BillerSettlementReport;
import com.paylink.reconciliation.dto.ReconciliationRunResponse;
import com.paylink.reconciliation.service.ReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin REST boundary for running nightly reconciliation on demand. */
@RestController
@RequireRole({AccountRole.ADMIN})
@RequestMapping("/api/v1/reconciliations")
@Tag(
    name = "Reconciliations",
    description = "Settlement report reconciliation against PayLink payments (ADMIN only).")
public class ReconciliationController {

  private final ReconciliationService reconciliationService;

  public ReconciliationController(ReconciliationService reconciliationService) {
    this.reconciliationService = reconciliationService;
  }

  @Operation(
      operationId = "runReconciliation",
      summary = "Run reconciliation",
      description =
          "Compares a biller settlement report against PayLink payment records and persists any discrepancies. Requires ADMIN role.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Reconciliation run completed"),
    @ApiResponse(
        responseCode = "400",
        description = "INVALID_INPUT — malformed settlement report",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping("/run")
  public ResponseEntity<ReconciliationRunResponse> run(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true) @RequestBody
          BillerSettlementReport report) {
    return ResponseEntity.ok(reconciliationService.runReconciliation(report));
  }
}
