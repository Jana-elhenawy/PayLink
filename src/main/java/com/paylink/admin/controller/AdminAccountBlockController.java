package com.paylink.admin.controller;

import com.paylink.admin.dto.AccountBlockRequest;
import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.common.config.OpenApiConfig;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.domain.account.AccountRole;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Support-only REST endpoints for blocking and unblocking user accounts (US-21, Section 9.3). */
@RestController
@RequestMapping("/api/admin/accounts")
@RequireRole({AccountRole.SUPPORT})
@Tag(name = "Account Administration", description = "Account block controls; despite the route prefix, current authorization requires SUPPORT role.")
@SecurityRequirement(name = OpenApiConfig.CALLER_ID_SECURITY_SCHEME)
public class AdminAccountBlockController {

  private final AccountBlockService accountBlockService;

  public AdminAccountBlockController(AccountBlockService accountBlockService) {
    this.accountBlockService = accountBlockService;
  }

  @Operation(summary = "Block account", description = "Blocks the selected user account. An optional reason may be supplied.")
  @ApiResponses({@ApiResponse(responseCode = "200", description = "Account block action completed"), @ApiResponse(responseCode = "401", description = "Caller ID missing or invalid", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "403", description = "SUPPORT role required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "404", description = "Account not found", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))})
  @PostMapping("/{userId}/block")
  public ResponseEntity<AccountBlockResponse> blockAccount(
      @Parameter(description = "User account ID", required = true) @PathVariable Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.block(userId, reason, caller));
  }

  @Operation(summary = "Unblock account", description = "Unblocks the selected user account. An optional reason may be supplied.")
  @ApiResponses({@ApiResponse(responseCode = "200", description = "Account unblock action completed"), @ApiResponse(responseCode = "401", description = "Caller ID missing or invalid", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "403", description = "SUPPORT role required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))), @ApiResponse(responseCode = "404", description = "Account not found", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))})
  @PostMapping("/{userId}/unblock")
  public ResponseEntity<AccountBlockResponse> unblockAccount(
      @Parameter(description = "User account ID", required = true) @PathVariable Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.unblock(userId, reason, caller));
  }
}
