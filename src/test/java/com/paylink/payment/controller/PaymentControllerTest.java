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
import com.paylink.payment.exception.IdempotencyKeyReusedException;
import com.paylink.payment.exception.PaymentNotFoundException;
import com.paylink.payment.model.PaymentStatus;
import com.paylink.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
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
    UUID id = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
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
                      "userId": "%s",
                      "walletId": "%s",
                      "billerCode": "ELECTROCO",
                      "serviceCode": "ELECTRICITY_BILL",
                      "accountIdentifier": "MTR-123",
                      "amount": 100.00
                    }
                    """
                        .formatted(userId, walletId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reference").value("PAY-CTRL-1"))
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  @DisplayName("POST /api/v1/payments maps IdempotencyKeyReusedException to 409 API error")
  void shouldMapIdempotencyConflictTo409() throws Exception {
    UUID userId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
    when(paymentService.createPayment(any())).thenThrow(new IdempotencyKeyReusedException("dup-1"));

    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "dup-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "userId": "%s",
                      "walletId": "%s",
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
}
