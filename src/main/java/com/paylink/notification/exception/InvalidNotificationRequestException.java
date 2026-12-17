package com.paylink.notification.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Raised when a notification request or query parameter is invalid. */
public class InvalidNotificationRequestException extends PayLinkException {

  public InvalidNotificationRequestException(String message) {
    super("INVALID_NOTIFICATION_REQUEST", message, HttpStatus.BAD_REQUEST);
  }
}
