package com.paylink.notification.port;

/** Outbound SMS delivery port. */
public interface SmsProvider {

  void sendSms(Integer userId, String message);
}
