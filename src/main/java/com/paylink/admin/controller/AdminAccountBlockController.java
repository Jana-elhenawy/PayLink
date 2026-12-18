package com.paylink.admin.controller;

import com.paylink.admin.dto.AccountBlockRequest;
import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.common.config.OpenApiConfig;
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
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Support-only REST endpoints for blocking and unblocking user accounts (US-21, Section 9.3). */
@RestController
@RequestMapping("/api/admin/accounts")
@RequireRole({AccountRole.SUPPORT})
@Tag(
    name = "Account Administration",
    description =
        "Account block controls; despite the route prefix, current authorization requires SUPPORT role.")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class AdminAccountBlockController {

  private final AccountBlockService accountBlockService;

  public AdminAccountBlockController(AccountBlockService accountBlockService) {
    this.accountBlockService = accountBlockService;
  }

  @Operation(
      summary = "Block a user account",
      description =
          "Blocks the specified user account with a required non-blank reason and records an audit entry. Requires SUPPORT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Account blocked (or already blocked)"),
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
        description = "ACCESS_DENIED — caller role is not SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "ACCOUNT_NOT_FOUND — userId does not exist",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping("/{userId}/block")
  public ResponseEntity<AccountBlockResponse> blockAccount(
      @Parameter(description = "Target user account ID (positive integer)", required = true)
          @PathVariable
          Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.block(userId, reason, caller));
  }

  @Operation(
      summary = "Unblock a user account",
      description =
          "Unblocks the specified user account with a required non-blank reason and records an audit entry. Requires SUPPORT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Account unblocked (or already unblocked)"),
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
        description = "ACCESS_DENIED — caller role is not SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "ACCOUNT_NOT_FOUND — userId does not exist",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping("/{userId}/unblock")
  public ResponseEntity<AccountBlockResponse> unblockAccount(
      @Parameter(description = "Target user account ID (positive integer)", required = true)
          @PathVariable
          Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.unblock(userId, reason, caller));
  }
}
