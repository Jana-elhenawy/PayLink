package com.paylink.payment.controller;

import com.paylink.payment.dto.RefundRequest;
import com.paylink.payment.dto.RefundResponse;
import com.paylink.payment.refund.RefundService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST boundary for refund orchestration.
 *
 * <p>Kept separate from {@code PaymentController} so the Part 1 API surface and its tests remain
 * untouched while both controllers share the {@code /api/v1/payments} base path.
 */
@RestController
@RequestMapping("/api/v1/payments")
public class RefundController {

  private final RefundService refundService;

  public RefundController(RefundService refundService) {
    this.refundService = refundService;
  }

  @PostMapping("/{id}/refund")
  public ResponseEntity<RefundResponse> refund(
      @PathVariable Integer id, @RequestBody(required = false) RefundRequest request) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(refundService.refundPayment(id, reason));
  }
}
