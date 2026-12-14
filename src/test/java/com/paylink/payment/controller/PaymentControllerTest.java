package com.paylink.payment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.payment.dto.BillInquiryResponse;
import com.paylink.payment.dto.PaymentResponse;
import com.paylink.payment.dto.PaymentStateTransitionDto;
import com.paylink.payment.dto.PaymentStatusResponse;
import com.paylink.payment.exception.IdempotencyKeyReusedException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.exception.PaymentRejectedException;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentController.class)
@Import(GlobalExceptionHandler.class)
class PaymentControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private PaymentService paymentService;

  @Test
  @DisplayName("POST /api/v1/payments/inquiries returns bill amount, fee, and total")
  void shouldReturnBillInquiry() throws Exception {
    when(paymentService.inquireBill(any()))
        .thenReturn(
            new BillInquiryResponse(
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-123",
                new BigDecimal("350.00"),
                new BigDecimal("0.00"),
                new BigDecimal("350.00"),
                "EGP",
                "INQ-1"));

    mockMvc
        .perform(
            post("/api/v1/payments/inquiries")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "billerCode": "ELECTROCO",
                      "serviceCode": "ELECTRICITY_BILL",
                      "accountIdentifier": "MTR-123"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billAmount").value(350.00))
        .andExpect(jsonPath("$.fee").value(0.00))
        .andExpect(jsonPath("$.totalAmount").value(350.00));
  }

  @Test
  @DisplayName("POST /api/v1/payments accepts Idempotency-Key header and returns payment")
  void shouldCreatePaymentUsingHeaderIdempotencyKey() throws Exception {
    Integer id = 101;
    Integer userId = 1;
    Integer walletId = 10;
    when(paymentService.createPayment(any()))
        .thenReturn(
            new PaymentResponse(
                id,
                "PAY-CTRL-1",
                "hdr-key-1",
                userId,
                walletId,
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-123",
                new BigDecimal("100.00"),
                new BigDecimal("0.00"),
                new BigDecimal("100.00"),
                "EGP",
                PaymentStatus.COMPLETED,
                null,
                null,
                Instant.now(),
                Instant.now()));

    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "hdr-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "userId": %d,
                      "walletId": %d,
                      "billerCode": "ELECTROCO",
                      "serviceCode": "ELECTRICITY_BILL",
                      "accountIdentifier": "MTR-123",
                      "amount": 100.00
                    }
                    """
                        .formatted(userId, walletId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(101))
        .andExpect(jsonPath("$.reference").value("PAY-CTRL-1"))
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  @DisplayName("POST /api/v1/payments maps IdempotencyKeyReusedException to 409 API error")
  void shouldMapIdempotencyConflictTo409() throws Exception {
    Integer userId = 1;
    Integer walletId = 10;
    when(paymentService.createPayment(any())).thenThrow(new IdempotencyKeyReusedException("dup-1"));

    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "dup-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "userId": %d,
                      "walletId": %d,
                      "billerCode": "ELECTROCO",
                      "serviceCode": "ELECTRICITY_BILL",
                      "accountIdentifier": "MTR-123",
                      "amount": 100.00
                    }
                    """
                        .formatted(userId, walletId)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"))
        .andExpect(jsonPath("$.status").value(409));
  }

  @Test
  @DisplayName("GET /api/v1/payments/{id} and /status retrieve payment by Integer ID")
  void shouldGetPaymentAndStatusByIntegerId() throws Exception {
    when(paymentService.getPaymentById(101))
        .thenReturn(
            new PaymentResponse(
                101,
                "PAY-GET-101",
                "idem-101",
                1,
                10,
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "MTR-123",
                new BigDecimal("100.00"),
                new BigDecimal("0.00"),
                new BigDecimal("100.00"),
                "EGP",
                PaymentStatus.COMPLETED,
                null,
                null,
                Instant.now(),
                Instant.now()));

    when(paymentService.getPaymentStatusById(101))
        .thenReturn(
            new PaymentStatusResponse(
                101,
                "PAY-GET-101",
                PaymentStatus.COMPLETED,
                null,
                null,
                Instant.now(),
                List.of(
                    new PaymentStateTransitionDto(
                        null,
                        PaymentStatus.INITIATED,
                        "PAYMENT_INITIATED",
                        "Payment created",
                        Instant.now()))));

    mockMvc
        .perform(get("/api/v1/payments/101"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(101))
        .andExpect(jsonPath("$.reference").value("PAY-GET-101"));

    mockMvc
        .perform(get("/api/v1/payments/101/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(101))
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  @DisplayName("GET /api/v1/payments/reference/{ref} returns 404 API error when missing")
  void shouldReturn404WhenPaymentMissing() throws Exception {
    when(paymentService.getPaymentByReference("MISSING-REF"))
        .thenThrow(new PaymentNotFoundException("MISSING-REF"));

    mockMvc
        .perform(get("/api/v1/payments/reference/MISSING-REF"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"))
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  @DisplayName("POST /api/v1/payments maps a blocked-account rejection to 403")
  void shouldMapBlockedAccountTo403() throws Exception {
    when(paymentService.createPayment(any()))
        .thenThrow(
            new PaymentRejectedException(
                "ACCOUNT_BLOCKED", "Account is temporarily blocked", HttpStatus.FORBIDDEN));

    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "blocked-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"))
        .andExpect(jsonPath("$.status").value(403));
  }

  @Test
  @DisplayName("POST /api/v1/payments maps a velocity rejection to 429")
  void shouldMapVelocityRejectionTo429() throws Exception {
    when(paymentService.createPayment(any()))
        .thenThrow(
            new PaymentRejectedException(
                "VELOCITY_LIMIT_EXCEEDED",
                "Too many payment attempts",
                HttpStatus.TOO_MANY_REQUESTS));

    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "velocity-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("VELOCITY_LIMIT_EXCEEDED"))
        .andExpect(jsonPath("$.status").value(429));
  }

  private static String paymentRequestBody() {
    return """
        {
          "userId": 1,
          "walletId": 10,
          "billerCode": "ELECTROCO",
          "serviceCode": "ELECTRICITY_BILL",
          "accountIdentifier": "MTR-123",
          "amount": 100.00
        }
        """;
  }
}
