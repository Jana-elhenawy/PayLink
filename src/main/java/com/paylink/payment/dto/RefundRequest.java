package com.paylink.payment.dto;

/** Optional body for a refund request; the reason is informational only. */
public record RefundRequest(String reason) {}
