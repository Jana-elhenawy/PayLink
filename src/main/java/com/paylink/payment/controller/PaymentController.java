package com.paylink.payment.controller;

import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.AccessDeniedException;
import com.paylink.common.security.CurrentUser;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import com.paylink.payment.dto.BillInquiryRequest;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.CreatePaymentRequest;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.exception.InvalidPaymentRequestException;
import com.paylink.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
@Tag(
    name = "Payments",
    description = "Bill inquiry, payment creation, and payment status operations.")
public class PaymentController {

  private final PaymentService paymentService;

  public PaymentController(PaymentService paymentService) {
    this.paymentService = paymentService;
  }

  @Operation(
      summary = "Inquire bill",
      description =
          "Returns bill amount, fee, and total for a biller/service/account before payment.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Inquiry completed"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid or malformed request",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Biller/service not found (when reported as not found)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "422",
        description = "Business validation failure (e.g. bill not found or inquiry unsupported)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "500",
        description = "Unexpected internal error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping("/inquiries")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT})
  public ResponseEntity<BillInquiryResponse> inquireBill(
      @Valid @RequestBody BillInquiryRequest request) {
    return ResponseEntity.ok(paymentService.inquireBill(request));
  }

  @Operation(
      summary = "Create payment",
      description =
          "Creates/processes a payment. Requires an idempotency key via Idempotency-Key header or request body field (Idempotency-Key).")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment created/processed"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid or malformed request / missing idempotency key",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description =
            "ACCESS_DENIED — unauthorized role, cross-customer access, or agentId mismatch",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Referenced resource not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Idempotency key reused with different payload",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "422",
        description = "Payment rejected by business rules",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "500",
        description = "Unexpected internal error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT})
  public ResponseEntity<PaymentResponse> createPayment(
      @Parameter(
              name = "Idempotency-Key",
              in = ParameterIn.HEADER,
              description = "Idempotency key for safe retries (also accepted in request body).",
              schema = @Schema(type = "string"))
          @RequestHeader(value = "Idempotency-Key", required = false)
          String headerIdempotencyKey,
      @Valid @RequestBody CreatePaymentRequest request,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    if (caller != null) {
      if (caller.role() == AccountRole.CUSTOMER) {
        if (!caller.userId().equals(request.userId())) {
          throw new AccessDeniedException(
              "Customers can only initiate payments for their own account.");
        }
        if (request.agentId() != null || request.agentWalletId() != null) {
          throw new AccessDeniedException(
              "Customers cannot specify agent attribution on self-service payments.");
        }
      }
      if (caller.role() == AccountRole.AGENT && !caller.userId().equals(request.agentId())) {
        throw new AccessDeniedException("Agent caller must specify a matching agentId.");
      }
    }
    CreatePaymentRequest effectiveRequest = resolveIdempotencyKey(headerIdempotencyKey, request);
    return ResponseEntity.ok(paymentService.createPayment(effectiveRequest));
  }

  @Operation(summary = "Get payment by id", description = "Returns a payment by numeric id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment found"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller is not owner, assigned agent, or SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Payment not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{id}")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT, AccountRole.SUPPORT})
  public ResponseEntity<PaymentResponse> getPaymentById(
      @Parameter(description = "Payment id", required = true) @PathVariable Integer id,
      HttpServletRequest httpRequest) {
    PaymentResponse response = paymentService.getPaymentById(id);
    enforceReadOwnership(httpRequest, response.userId(), response.agentId());
    return ResponseEntity.ok(response);
  }

  @Operation(
      summary = "Get payment by reference",
      description = "Returns a payment by payment reference.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment found"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller is not owner, assigned agent, or SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Payment not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/reference/{reference}")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT, AccountRole.SUPPORT})
  public ResponseEntity<PaymentResponse> getPaymentByReference(
      @Parameter(description = "Payment reference", required = true) @PathVariable String reference,
      HttpServletRequest httpRequest) {
    PaymentResponse response = paymentService.getPaymentByReference(reference);
    enforceReadOwnership(httpRequest, response.userId(), response.agentId());
    return ResponseEntity.ok(response);
  }

  @Operation(
      summary = "Get payment status by id",
      description = "Returns payment status and transition history by numeric id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment found"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller is not owner, assigned agent, or SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Payment not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{id}/status")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT, AccountRole.SUPPORT})
  public ResponseEntity<PaymentStatusResponse> getPaymentStatusById(
      @Parameter(description = "Payment id", required = true) @PathVariable Integer id,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    if (caller != null
        && (caller.role() == AccountRole.CUSTOMER || caller.role() == AccountRole.AGENT)) {
      PaymentResponse payment = paymentService.getPaymentById(id);
      enforceReadOwnership(httpRequest, payment.userId(), payment.agentId());
    }
    return ResponseEntity.ok(paymentService.getPaymentStatusById(id));
  }

  @Operation(
      summary = "Get payment status by reference",
      description = "Returns payment status and transition history by payment reference.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment found"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller is not owner, assigned agent, or SUPPORT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Payment not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/reference/{reference}/status")
  @RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT, AccountRole.SUPPORT})
  public ResponseEntity<PaymentStatusResponse> getPaymentStatusByReference(
      @Parameter(description = "Payment reference", required = true) @PathVariable String reference,
      HttpServletRequest httpRequest) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    if (caller != null
        && (caller.role() == AccountRole.CUSTOMER || caller.role() == AccountRole.AGENT)) {
      PaymentResponse payment = paymentService.getPaymentByReference(reference);
      enforceReadOwnership(httpRequest, payment.userId(), payment.agentId());
    }
    return ResponseEntity.ok(paymentService.getPaymentStatusByReference(reference));
  }

  private static void enforceReadOwnership(
      HttpServletRequest httpRequest, Integer ownerUserId, Integer agentId) {
    CurrentUser caller = (CurrentUser) httpRequest.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
    if (caller == null) {
      return;
    }
    if (caller.role() == AccountRole.CUSTOMER && !caller.userId().equals(ownerUserId)) {
      throw new AccessDeniedException("Access denied to payment.");
    }
    if (caller.role() == AccountRole.AGENT && !caller.userId().equals(agentId)) {
      throw new AccessDeniedException("Access denied to payment.");
    }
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
