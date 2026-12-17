package com.paylink.admin.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when an admin/support operation targets a non-existent user account. */
public class AccountNotFoundException extends PayLinkException {

  public AccountNotFoundException(Integer userId) {
    super("ACCOUNT_NOT_FOUND", "Account not found: " + userId, HttpStatus.NOT_FOUND);
  }
}
