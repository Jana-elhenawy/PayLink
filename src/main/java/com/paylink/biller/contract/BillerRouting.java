package com.paylink.biller.contract;

import java.time.Duration;

/**
 * Non-secret routing information required to reach one biller provider.
 *
 * <p>Credential references are environment-variable names, never secret values. API responses must
 * never include this record.
 */
public record BillerRouting(
    String providerCode,
    String baseUrl,
    String apiVersion,
    Duration timeout,
    String credentialReference) {

  public BillerRouting {
    if (providerCode == null || providerCode.isBlank()) {
      throw new IllegalArgumentException("providerCode must not be blank");
    }
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalArgumentException("baseUrl must not be blank");
    }
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
  }
}
