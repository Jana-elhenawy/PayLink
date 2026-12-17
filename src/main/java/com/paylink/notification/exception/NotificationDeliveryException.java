package com.paylink.notification.exception;

/** Signals a transient or permanent failure from an external notification provider. */
public class NotificationDeliveryException extends RuntimeException {

  public NotificationDeliveryException(String message) {
    super(message);
  }

  public NotificationDeliveryException(String message, Throwable cause) {
    super(message, cause);
  }
}
