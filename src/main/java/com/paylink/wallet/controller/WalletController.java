package com.paylink.wallet.controller;

import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.wallet.dto.LedgerEntryResponse;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.service.WalletQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for wallet balance and transaction history (US-03, NFR-09). */
@RestController
@RequestMapping("/api/wallets")
@RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT})
@Tag(
    name = "Wallets",
    description = "Ledger-derived wallet balances and transaction history (US-03)")
public class WalletController {

  private final WalletQueryService walletQueryService;

  public WalletController(WalletQueryService walletQueryService) {
    this.walletQueryService = walletQueryService;
  }

  @GetMapping("/me")
  @Operation(
      summary = "Get caller's wallet balances",
      description =
          "Returns available and held EGP balances derived from immutable ledger entries. Requires CUSTOMER or AGENT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet balances returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "WALLET_NOT_FOUND — wallet not found for caller",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<WalletBalanceResponse> getMyWallet(HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.ok(walletQueryService.getMyBalances(caller));
  }

  @GetMapping("/me/transactions")
  @Operation(
      summary = "Get caller's wallet transaction history",
      description =
          "Returns newest-first paginated ledger entries for the caller's own wallet. Requires CUSTOMER or AGENT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Paginated ledger entries returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "WALLET_NOT_FOUND — wallet not found for caller",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<Page<LedgerEntryResponse>> getMyTransactions(
      HttpServletRequest httpRequest,
      @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.ok(walletQueryService.getMyHistory(caller, pageable));
  }

  @GetMapping("/{walletId}")
  @Operation(
      summary = "Get wallet balances by ID (own wallet only)",
      description =
          "Returns available and held balances if walletId belongs to the authenticated caller; otherwise returns ACCESS_DENIED (403).")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet balances returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — wallet does not belong to caller or role unauthorized",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<WalletBalanceResponse> getWalletById(
      @Parameter(description = "Wallet ID", required = true) @PathVariable Integer walletId,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.ok(walletQueryService.getWalletBalances(walletId, caller));
  }

  @GetMapping("/{walletId}/transactions")
  @Operation(
      summary = "Get wallet transaction history by ID (own wallet only)",
      description =
          "Returns newest-first paginated ledger entries if walletId belongs to the authenticated caller; otherwise returns ACCESS_DENIED (403).")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Paginated ledger entries returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — wallet does not belong to caller or role unauthorized",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<Page<LedgerEntryResponse>> getWalletTransactionsById(
      @Parameter(description = "Wallet ID", required = true) @PathVariable Integer walletId,
      HttpServletRequest httpRequest,
      @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    return ResponseEntity.ok(walletQueryService.getWalletHistory(walletId, caller, pageable));
  }
}
