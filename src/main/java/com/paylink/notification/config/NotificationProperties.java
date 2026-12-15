package com.paylink.notification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration properties for notification retries and stub provider behavior (AC-23.6, HC-5). */
@ConfigurationProperties(prefix = "paylink.notifications")
public class NotificationProperties {

  private int maxRetries = 3;
  private Duration retryInterval = Duration.ofMinutes(1);
  private long pollIntervalMs = 5000L;
  private boolean schedulingEnabled = true;
  private final ChannelStub sms = new ChannelStub();
  private final ChannelStub push = new ChannelStub();

  public int getMaxRetries() {
    return maxRetries;
  }

  public void setMaxRetries(int maxRetries) {
    this.maxRetries = maxRetries;
  }

  public Duration getRetryInterval() {
    return retryInterval;
  }

  public void setRetryInterval(Duration retryInterval) {
    this.retryInterval = retryInterval;
  }

  public long getPollIntervalMs() {
    return pollIntervalMs;
  }

  public void setPollIntervalMs(long pollIntervalMs) {
    this.pollIntervalMs = pollIntervalMs;
  }

  public boolean isSchedulingEnabled() {
    return schedulingEnabled;
  }

  public void setSchedulingEnabled(boolean schedulingEnabled) {
    this.schedulingEnabled = schedulingEnabled;
  }

  public ChannelStub getSms() {
    return sms;
  }

  public ChannelStub getPush() {
    return push;
  }

  /** Per-channel stub configuration supporting HC-5 failure simulation. */
  public static class ChannelStub {

    private boolean failAlways = false;

    public boolean isFailAlways() {
      return failAlways;
    }

    public void setFailAlways(boolean failAlways) {
      this.failAlways = failAlways;
    }
  }
}
