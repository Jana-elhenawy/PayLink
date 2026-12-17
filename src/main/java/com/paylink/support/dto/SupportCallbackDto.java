package com.paylink.support.dto;

import java.time.Instant;

/** Callback event record (including ignored duplicates) shown in support payment history. */
public record SupportCallbackDto(
    String eventId, String callbackStatus, boolean duplicateIgnored, Instant receivedAt) {}
