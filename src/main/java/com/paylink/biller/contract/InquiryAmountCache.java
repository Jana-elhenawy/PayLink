package com.paylink.biller.contract;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Short-lived in-process record of the amount returned by a live inquiry.
 *
 * <p>This is used to enforce BI-06 (AquaCo must never be sent more than the inquired amount)
 * without changing Mazen's payment command contract. A clustered deployment should replace it with
 * a shared store; this implementation is safe for the local modular monolith.
 */
@Component
public class InquiryAmountCache {

  private static final java.time.Duration TTL = java.time.Duration.ofMinutes(10);

  private final Map<String, Entry> entries = new ConcurrentHashMap<>();

  public void put(
      String billerCode, String serviceCode, String accountIdentifier, BigDecimal amount) {
    String key = key(billerCode, serviceCode, accountIdentifier);
    entries.put(key, new Entry(amount, Instant.now().plus(TTL)));
  }

  public Optional<BigDecimal> find(
      String billerCode, String serviceCode, String accountIdentifier) {
    String key = key(billerCode, serviceCode, accountIdentifier);
    Entry entry = entries.get(key);
    if (entry == null) {
      return Optional.empty();
    }
    if (entry.expiresAt().isBefore(Instant.now())) {
      entries.remove(key);
      return Optional.empty();
    }
    return Optional.of(entry.amount());
  }

  public void remove(String billerCode, String serviceCode, String accountIdentifier) {
    entries.remove(key(billerCode, serviceCode, accountIdentifier));
  }

  private static String key(String billerCode, String serviceCode, String accountIdentifier) {
    return normalize(billerCode)
        + "|"
        + normalize(serviceCode)
        + "|"
        + normalize(accountIdentifier);
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  private record Entry(BigDecimal amount, Instant expiresAt) {}
}
