package com.paylink.notification.port;

/** Outbound push notification delivery port. */
public interface PushProvider {

  void sendPush(Integer userId, String message);
}
