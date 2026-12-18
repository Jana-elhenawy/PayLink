package com.paylink.reconciliation.controller;

import com.paylink.reconciliation.dto.BillerSettlementReport;
import com.paylink.reconciliation.dto.ReconciliationRunResponse;
import com.paylink.reconciliation.service.ReconciliationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin REST boundary for running nightly reconciliation on demand. */
@RestController
@RequestMapping("/api/v1/reconciliations")
public class ReconciliationController {

  private final ReconciliationService reconciliationService;

  public ReconciliationController(ReconciliationService reconciliationService) {
    this.reconciliationService = reconciliationService;
  }

  @PostMapping("/run")
  public ResponseEntity<ReconciliationRunResponse> run(@RequestBody BillerSettlementReport report) {
    return ResponseEntity.ok(reconciliationService.runReconciliation(report));
  }
}
