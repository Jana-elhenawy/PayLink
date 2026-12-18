package com.paylink.account.controller;

import com.paylink.account.dto.AccountResponse;
import com.paylink.account.dto.RegisterRequest;
import com.paylink.account.dto.VerificationUpgradeRequest;
import com.paylink.account.service.AccountService;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for customer registration (US-01) and admin verification upgrade (US-02). */
@RestController
@Tag(
    name = "Accounts",
    description = "Customer registration and verification management (US-01, US-02)")
public class AccountController {

  private final AccountService accountService;

  public AccountController(AccountService accountService) {
    this.accountService = accountService;
  }

  @PostMapping("/api/accounts/register")
  @SecurityRequirements
  @Operation(
      summary = "Register a new customer account",
      description =
          "Public endpoint that registers a BASIC customer account, hashes credentials with PBKDF2-HMAC-SHA256, and creates an EGP wallet with 0.00 balance.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Customer account and wallet created"),
    @ApiResponse(
        responseCode = "400",
        description = "INVALID_INPUT — missing/invalid fullName, mobileNumber, or password",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "MOBILE_ALREADY_REGISTERED — mobile number already belongs to an account",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<AccountResponse> register(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true)
          @RequestBody(required = false)
          RegisterRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(accountService.registerCustomer(request));
  }

  @PostMapping("/api/admin/accounts/{userId}/verify")
  @RequireRole({AccountRole.ADMIN})
  @Operation(
      summary = "Upgrade customer verification level to VERIFIED",
      description =
          "Upgrades a BASIC account to VERIFIED with a required audit reason. Requires ADMIN role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Account upgraded to VERIFIED"),
    @ApiResponse(
        responseCode = "400",
        description = "INVALID_INPUT — non-positive userId or missing/blank reason",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "ACCOUNT_NOT_FOUND — userId does not exist",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "ALREADY_VERIFIED — account is already VERIFIED",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<AccountResponse> upgradeVerification(
      @Parameter(description = "Target user account ID (positive integer)", required = true)
          @PathVariable
          Integer userId,
      @RequestBody(required = false) VerificationUpgradeRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountService.upgradeToVerified(userId, reason, caller));
  }
}
