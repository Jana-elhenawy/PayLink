package com.paylink.payment.service;

import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Computes deterministic SHA-256 fingerprints for payment requests to detect payload mismatches.
 */
@Component
public class RequestHashCalculator {

  public String hash(CreatePaymentRequest request) {
    if (request == null) {
      throw new InvalidPaymentRequestException("Payment request must not be null");
    }
    BigDecimal normalizedAmount = normalizeAmount(request.amount());
    String canonicalPayload =
        String.join(
            "|",
            String.valueOf(request.userId()),
            String.valueOf(request.walletId()),
            normalizeText(request.billerCode()),
            normalizeText(request.serviceCode()),
            normalizeText(request.accountIdentifier()),
            normalizedAmount.toPlainString());

    // Preserve Part 1 hashes for non-agent payments while binding agent attribution to the
    // idempotency fingerprint when it is present.
    if (request.agentId() != null || request.agentWalletId() != null) {
      canonicalPayload = canonicalPayload + "|" + request.agentId() + "|" + request.agentWalletId();
    }

    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hashedBytes = digest.digest(canonicalPayload.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hashedBytes);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 algorithm not available", ex);
    }
  }

  private static BigDecimal normalizeAmount(BigDecimal amount) {
    if (amount == null) {
      throw new InvalidPaymentRequestException("amount must not be null");
    }
    BigDecimal stripped = amount.stripTrailingZeros();
    if (stripped.scale() > 2) {
      throw new InvalidPaymentRequestException("amount must have at most two decimal places");
    }
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidPaymentRequestException("amount must be greater than zero");
    }
    return amount.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static String normalizeText(String value) {
    return value == null ? "" : value.trim();
  }
}
