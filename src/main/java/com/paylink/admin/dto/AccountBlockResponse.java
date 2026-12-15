package com.paylink.admin.dto;

import java.time.Instant;

/** Response payload for support account block and unblock operations (US-21). */
public record AccountBlockResponse(
    Integer userId,
    boolean blocked,
    boolean changed,
    String reason,
    Instant blockedAt,
    String message) {}
