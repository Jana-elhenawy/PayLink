package com.paylink.topup.controller;

import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.topup.dto.AgentCashTopUpRequest;
import com.paylink.topup.dto.CardTopUpRequest;
import com.paylink.topup.dto.TopUpResponse;
import com.paylink.topup.service.TopUpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for customer/agent card top-ups and agent cash top-ups (US-04, NFR-09). */
@RestController
@Tag(name = "Top-ups", description = "Simulated card and agent cash wallet top-ups (US-04)")
public class TopUpController {

  private final TopUpService topUpService;

  public TopUpController(TopUpService topUpService) {
    this.topUpService = topUpService;
  }

  @PostMapping("/api/wallets/me/top-ups/card")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT})
  @Operation(
      summary = "Top up own wallet using a simulated card token",
      description =
          "Idempotently credits the caller's own wallet via the simulated card gateway. Requires CUSTOMER or AGENT role via X-Caller-Id and an Idempotency-Key header.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Top-up approved and wallet credited"),
    @ApiResponse(
        responseCode = "400",
        description = "IDEMPOTENCY_KEY_REQUIRED or INVALID_AMOUNT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — targetWalletId is not owned by caller or role unauthorized",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "IDEMPOTENCY_CONFLICT — Idempotency-Key reused with different payload",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "422",
        description = "CARD_DECLINED — simulated gateway declined the card token",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<TopUpResponse> topUpByCard(
      @Parameter(description = "Unique idempotency key for safe retries", required = true)
          @RequestHeader(value = "Idempotency-Key", required = false)
          String idempotencyKey,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true)
          @RequestBody(required = false)
          CardTopUpRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(topUpService.topUpByCard(caller, request, idempotencyKey));
  }

  @PostMapping("/api/agent/top-ups/cash")
  @RequireRole({AccountRole.AGENT})
  @Operation(
      summary = "Perform an agent cash top-up for a customer",
      description =
          "Atomically debits the agent's wallet and credits the customer's wallet in a single financial operation. Requires AGENT role via X-Caller-Id and an Idempotency-Key header.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Cash top-up completed atomically"),
    @ApiResponse(
        responseCode = "400",
        description = "IDEMPOTENCY_KEY_REQUIRED or INVALID_AMOUNT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller is not AGENT or target is not a CUSTOMER",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "WALLET_NOT_FOUND — agent or customer wallet not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "IDEMPOTENCY_CONFLICT — Idempotency-Key reused with different payload",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "422",
        description = "INSUFFICIENT_AGENT_FUNDS — agent wallet balance is lower than amount",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<TopUpResponse> cashTopUpForCustomer(
      @Parameter(description = "Unique idempotency key for safe retries", required = true)
          @RequestHeader(value = "Idempotency-Key", required = false)
          String idempotencyKey,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true)
          @RequestBody(required = false)
          AgentCashTopUpRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(topUpService.cashTopUpForCustomer(caller, request, idempotencyKey));
  }
}
