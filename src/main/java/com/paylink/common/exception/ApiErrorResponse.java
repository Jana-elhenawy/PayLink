package com.paylink.common.exception;

import java.time.Instant;

/** Standard API error payload matching PayLink API conventions. */
public record ApiErrorResponse(Instant timestamp, int status, String code, String message) {}
