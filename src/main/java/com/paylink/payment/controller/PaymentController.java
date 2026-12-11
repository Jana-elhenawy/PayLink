package com.paylink.payment.controller;

import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin REST boundary for bill inquiries, payment creation, and payment status lookups. */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

  private final PaymentService paymentService;

  public PaymentController(PaymentService paymentService) {
    this.paymentService = paymentService;
  }

  @PostMapping("/inquiries")
  public ResponseEntity<BillInquiryResponse> inquireBill(
      @Valid @RequestBody BillInquiryRequest request) {
    return ResponseEntity.ok(paymentService.inquireBill(request));
  }

  @PostMapping
  public ResponseEntity<PaymentResponse> createPayment(
      @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
      @Valid @RequestBody CreatePaymentRequest request) {
    CreatePaymentRequest effectiveRequest = resolveIdempotencyKey(headerIdempotencyKey, request);
    return ResponseEntity.ok(paymentService.createPayment(effectiveRequest));
  }

  @GetMapping("/{id}")
  public ResponseEntity<PaymentResponse> getPaymentById(@PathVariable UUID id) {
    return ResponseEntity.ok(paymentService.getPaymentById(id));
  }

  @GetMapping("/reference/{reference}")
  public ResponseEntity<PaymentResponse> getPaymentByReference(@PathVariable String reference) {
    return ResponseEntity.ok(paymentService.getPaymentByReference(reference));
  }

  @GetMapping("/{id}/status")
  public ResponseEntity<PaymentStatusResponse> getPaymentStatusById(@PathVariable UUID id) {
    return ResponseEntity.ok(paymentService.getPaymentStatusById(id));
  }

  @GetMapping("/reference/{reference}/status")
  public ResponseEntity<PaymentStatusResponse> getPaymentStatusByReference(
      @PathVariable String reference) {
    return ResponseEntity.ok(paymentService.getPaymentStatusByReference(reference));
  }

  private static CreatePaymentRequest resolveIdempotencyKey(
      String headerKey, CreatePaymentRequest request) {
    boolean hasHeader = headerKey != null && !headerKey.isBlank();
    boolean hasBody = request.idempotencyKey() != null && !request.idempotencyKey().isBlank();
    if (hasHeader && hasBody && !headerKey.trim().equals(request.idempotencyKey().trim())) {
      throw new InvalidPaymentRequestException(
          "Idempotency-Key header does not match body idempotencyKey.");
    }
    if (hasHeader && !hasBody) {
      return request.withIdempotencyKey(headerKey.trim());
    }
    return request;
  }
}
