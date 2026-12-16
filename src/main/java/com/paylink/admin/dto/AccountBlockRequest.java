package com.paylink.admin.dto;

/** Request payload for blocking or unblocking a user account (AC-21.3). */
public record AccountBlockRequest(String reason) {}
