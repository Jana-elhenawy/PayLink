package com.paylink.reconciliation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.reconciliation.dto.ReconciliationDiscrepancyResponse;
import com.paylink.reconciliation.dto.ReconciliationRunResponse;
import com.paylink.reconciliation.model.DiscrepancySeverity;
import com.paylink.reconciliation.model.DiscrepancyType;
import com.paylink.reconciliation.model.ReconciliationStatus;
import com.paylink.reconciliation.service.ReconciliationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** TDD Red Phase: POST /api/v1/reconciliations/run contract. */
@WebMvcTest(ReconciliationController.class)
@Import(GlobalExceptionHandler.class)
class ReconciliationControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private ReconciliationService reconciliationService;

  @Test
  @DisplayName("POST /api/v1/reconciliations/run returns the persisted run summary")
  void shouldRunReconciliation() throws Exception {
    when(reconciliationService.runReconciliation(any()))
        .thenReturn(
            new ReconciliationRunResponse(
                900,
                "ELECTROCO",
                LocalDate.parse("2026-12-14"),
                ReconciliationStatus.COMPLETED_WITH_DISCREPANCIES,
                1,
                1,
                0,
                1,
                1,
                List.of(
                    new ReconciliationDiscrepancyResponse(
                        1,
                        "PAY-REC-CRIT-1",
                        DiscrepancyType.PAID_AT_BILLER_FAILED_IN_PAYLINK,
                        DiscrepancySeverity.CRITICAL,
                        "PAID",
                        "FAILED",
                        new BigDecimal("100.00"),
                        new BigDecimal("100.00"),
                        "Biller settled a failed payment"))));

    mockMvc
        .perform(
            post("/api/v1/reconciliations/run")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "billerCode": "ELECTROCO",
                      "settlementDate": "2026-12-14",
                      "items": [
                        {
                          "paymentReference": "PAY-REC-CRIT-1",
                          "amount": 100.00,
                          "billerStatus": "PAID",
                          "billerTransactionId": "BT-CRIT"
                        }
                      ]
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.runId").value(900))
        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.status").value("COMPLETED_WITH_DISCREPANCIES"))
        .andExpect(jsonPath("$.discrepancyCount").value(1))
        .andExpect(jsonPath("$.criticalDiscrepancyCount").value(1))
        .andExpect(jsonPath("$.discrepancies[0].type").value("PAID_AT_BILLER_FAILED_IN_PAYLINK"))
        .andExpect(jsonPath("$.discrepancies[0].severity").value("CRITICAL"));
  }

  @Test
  @DisplayName("An invalid settlement report maps to HTTP 400 INVALID_INPUT")
  void shouldMapInvalidReportTo400() throws Exception {
    when(reconciliationService.runReconciliation(any()))
        .thenThrow(new InvalidPaymentRequestException("billerCode must not be blank"));

    mockMvc
        .perform(
            post("/api/v1/reconciliations/run")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"billerCode": "  ", "settlementDate": "2026-12-14", "items": []}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.status").value(400));
  }
}
