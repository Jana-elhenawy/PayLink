package com.paylink.payment.controller;

import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.payment.dto.RefundRequest;
import com.paylink.payment.dto.RefundResponse;
import com.paylink.payment.refund.RefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin REST boundary for refund orchestration. */
@RestController
@RequireRole({AccountRole.SUPPORT, AccountRole.ADMIN})
@RequestMapping("/api/v1/payments")
@Tag(name = "Refunds", description = "Refund operations for failed payments.")
public class RefundController {

  private final RefundService refundService;

  public RefundController(RefundService refundService) {
    this.refundService = refundService;
  }

  @Operation(
      operationId = "refundPayment",
      summary = "Refund a payment",
      description =
          "Releases the hold and refunds a failed payment. Requires SUPPORT or ADMIN role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Refund processed"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content =
            @Content(
                schema =
                    @Schema(implementation = com.paylink.common.exception.ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not SUPPORT or ADMIN",
        content =
            @Content(
                schema =
                    @Schema(implementation = com.paylink.common.exception.ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Payment not found",
        content =
            @Content(
                schema =
                    @Schema(implementation = com.paylink.common.exception.ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Payment is not refundable",
        content =
            @Content(
                schema =
                    @Schema(implementation = com.paylink.common.exception.ApiErrorResponse.class)))
  })
  @PostMapping("/{id}/refund")
  public ResponseEntity<RefundResponse> refund(
      @PathVariable Integer id, @RequestBody(required = false) RefundRequest request) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(refundService.refundPayment(id, reason));
  }
}
