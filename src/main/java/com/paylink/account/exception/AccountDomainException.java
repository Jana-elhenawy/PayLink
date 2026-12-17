package com.paylink.account.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Domain exceptions for customer registration and verification upgrade (US-01, US-02). */
public class AccountDomainException extends PayLinkException {

  private AccountDomainException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }

  public static AccountDomainException mobileAlreadyRegistered() {
    return new AccountDomainException(
        "MOBILE_ALREADY_REGISTERED", "Mobile number is already registered", HttpStatus.CONFLICT);
  }

  public static AccountDomainException alreadyVerified(Integer userId) {
    return new AccountDomainException(
        "ALREADY_VERIFIED", "Account " + userId + " is already VERIFIED", HttpStatus.CONFLICT);
  }

  public static AccountDomainException invalidInput(String message) {
    return new AccountDomainException("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
