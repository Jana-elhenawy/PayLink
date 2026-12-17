package com.paylink.wallet.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a wallet or hold target cannot be found. */
public class WalletNotFoundException extends PayLinkException {

  public WalletNotFoundException(String message) {
    super("WALLET_NOT_FOUND", message, HttpStatus.NOT_FOUND);
  }
}
