package com.paylink.support.dto;

import java.time.Instant;

/** Biller response record shown in support payment history (AC-20.2). */
public record SupportBillerResponseDto(
    String billerCode, String responseCode, String status, String message, Instant occurredAt) {}
