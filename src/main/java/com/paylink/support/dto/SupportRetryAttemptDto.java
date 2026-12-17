package com.paylink.support.dto;

import java.time.Instant;

/** Biller re-query / retry attempt record shown in support payment history (AC-20.2). */
public record SupportRetryAttemptDto(
    int attemptNumber, String outcome, String detail, Instant attemptedAt) {}
