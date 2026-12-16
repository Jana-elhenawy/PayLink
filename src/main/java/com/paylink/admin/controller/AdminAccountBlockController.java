package com.paylink.admin.controller;

import com.paylink.admin.dto.AccountBlockRequest;
import com.paylink.admin.dto.AccountBlockResponse;
import com.paylink.admin.service.AccountBlockService;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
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
public class AdminAccountBlockController {

  private final AccountBlockService accountBlockService;

  public AdminAccountBlockController(AccountBlockService accountBlockService) {
    this.accountBlockService = accountBlockService;
  }

  @PostMapping("/{userId}/block")
  public ResponseEntity<AccountBlockResponse> blockAccount(
      @PathVariable Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.block(userId, reason, caller));
  }

  @PostMapping("/{userId}/unblock")
  public ResponseEntity<AccountBlockResponse> unblockAccount(
      @PathVariable Integer userId,
      @RequestBody(required = false) AccountBlockRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(accountBlockService.unblock(userId, reason, caller));
  }
}
