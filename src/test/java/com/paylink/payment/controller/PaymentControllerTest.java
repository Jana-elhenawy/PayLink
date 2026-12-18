package com.paylink.payment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.common.exception.GlobalExceptionHandler;
import com.paylink.common.security.CallerAccountRepository;
import com.paylink.common.security.HeaderCurrentUserProvider;
import com.paylink.common.security.SecurityWebConfig;
import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentController.class)
@Import({GlobalExceptionHandler.class, SecurityWebConfig.class})
class PaymentControllerTest {

  private static final int CUSTOMER_ID = 1;

  @Autowired private MockMvc mockMvc;

  @MockitoBean private PaymentService paymentService;
  @MockitoBean private CallerAccountRepository callerAccountRepository;

  @BeforeEach
  void setUpCaller() {
    mockCaller(CUSTOMER_ID, AccountRole.CUSTOMER);
  }

  private void mockCaller(int id, AccountRole role) {
    UserAccount caller = mock(UserAccount.class);
    when(caller.getId()).thenReturn(id);
    when(caller.getAccountRole()).thenReturn(role);
    when(callerAccountRepository.findById(id)).thenReturn(Optional.of(caller));
  }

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
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID)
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
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID)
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
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID)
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
        .perform(
            get("/api/v1/payments/101")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(101))
        .andExpect(jsonPath("$.reference").value("PAY-GET-101"));

    mockMvc
        .perform(
            get("/api/v1/payments/101/status")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID))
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
        .perform(
            get("/api/v1/payments/reference/MISSING-REF")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID))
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
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID)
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
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, CUSTOMER_ID)
                .header("Idempotency-Key", "velocity-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("VELOCITY_LIMIT_EXCEEDED"))
        .andExpect(jsonPath("$.status").value(429));
  }

  @Test
  @DisplayName("Unauthenticated payment request returns 401 AUTHENTICATION_REQUIRED")
  void shouldRejectUnauthenticatedPayment() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "unauth-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    verifyNoInteractions(paymentService);
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"SUPPORT", "ADMIN", "FINANCE"})
  @DisplayName("Non-customer/agent roles cannot create payments (403 ACCESS_DENIED)")
  void shouldRejectUnauthorizedCreateRoles(AccountRole role) throws Exception {
    mockCaller(99, role);
    mockMvc
        .perform(
            post("/api/v1/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 99)
                .header("Idempotency-Key", "role-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(paymentService);
  }

  @Test
  @DisplayName("Customer cannot initiate payment for another userId (403 ACCESS_DENIED)")
  void shouldRejectCrossCustomerPaymentCreation() throws Exception {
    mockCaller(2, AccountRole.CUSTOMER);
    mockMvc
        .perform(
            post("/api/v1/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 2)
                .header("Idempotency-Key", "cross-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(paymentService);
  }

  @Test
  @DisplayName("Customer cannot read another customer's payment (403 ACCESS_DENIED)")
  void shouldRejectCrossCustomerPaymentRead() throws Exception {
    mockCaller(2, AccountRole.CUSTOMER);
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
                new BigDecimal("2.50"),
                new BigDecimal("102.50"),
                "EGP",
                PaymentStatus.COMPLETED,
                null,
                null,
                Instant.now(),
                Instant.now()));

    mockMvc
        .perform(get("/api/v1/payments/101").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 2))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
  }

  @Test
  @DisplayName("Agent cannot create payment without agentId (403 ACCESS_DENIED)")
  void shouldRejectAgentPaymentWithMissingAgentId() throws Exception {
    mockCaller(77, AccountRole.AGENT);
    mockMvc
        .perform(
            post("/api/v1/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77)
                .header("Idempotency-Key", "agent-missing-id")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentRequestBody()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(paymentService);
  }

  @Test
  @DisplayName("Agent cannot create payment using another agent's ID (403 ACCESS_DENIED)")
  void shouldRejectAgentPaymentWithDifferentAgentId() throws Exception {
    mockCaller(77, AccountRole.AGENT);
    mockMvc
        .perform(
            post("/api/v1/payments")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77)
                .header("Idempotency-Key", "agent-spoof-id")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "userId": 1,
                      "walletId": 10,
                      "agentId": 88,
                      "agentWalletId": 880,
                      "billerCode": "ELECTROCO",
                      "serviceCode": "ELECTRICITY_BILL",
                      "accountIdentifier": "MTR-123",
                      "amount": 100.00
                    }
                    """))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    verifyNoInteractions(paymentService);
  }

  @Test
  @DisplayName("Agent can read their own payment and status, but not another agent's payment")
  void shouldEnforceAgentReadOwnershipOnPaymentAndStatus() throws Exception {
    mockCaller(77, AccountRole.AGENT);
    PaymentResponse ownPayment =
        new PaymentResponse(
            201,
            "PAY-AGT-201",
            "idem-201",
            1,
            10,
            77,
            770,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-123",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"),
            new BigDecimal("102.50"),
            "EGP",
            PaymentStatus.COMPLETED,
            null,
            null,
            Instant.now(),
            Instant.now());
    PaymentResponse otherAgentPayment =
        new PaymentResponse(
            202,
            "PAY-AGT-202",
            "idem-202",
            1,
            10,
            88,
            880,
            "ELECTROCO",
            "ELECTRICITY_BILL",
            "MTR-123",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"),
            new BigDecimal("102.50"),
            "EGP",
            PaymentStatus.COMPLETED,
            null,
            null,
            Instant.now(),
            Instant.now());
    PaymentStatusResponse statusResp =
        new PaymentStatusResponse(
            201, "PAY-AGT-201", PaymentStatus.COMPLETED, null, null, Instant.now(), List.of());

    when(paymentService.getPaymentById(201)).thenReturn(ownPayment);
    when(paymentService.getPaymentByReference("PAY-AGT-201")).thenReturn(ownPayment);
    when(paymentService.getPaymentStatusById(201)).thenReturn(statusResp);
    when(paymentService.getPaymentStatusByReference("PAY-AGT-201")).thenReturn(statusResp);
    when(paymentService.getPaymentById(202)).thenReturn(otherAgentPayment);
    when(paymentService.getPaymentByReference("PAY-AGT-202")).thenReturn(otherAgentPayment);

    mockMvc
        .perform(get("/api/v1/payments/201").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(201));

    mockMvc
        .perform(
            get("/api/v1/payments/201/status")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(201));

    mockMvc
        .perform(
            get("/api/v1/payments/reference/PAY-AGT-201/status")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(201));

    mockMvc
        .perform(get("/api/v1/payments/202").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            get("/api/v1/payments/reference/PAY-AGT-202")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            get("/api/v1/payments/202/status")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

    mockMvc
        .perform(
            get("/api/v1/payments/reference/PAY-AGT-202/status")
                .header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 77))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
  }

  @Test
  @DisplayName("Support can read any payment and status, while Admin is denied")
  void shouldAllowSupportReadAndDenyAdmin() throws Exception {
    mockCaller(30, AccountRole.SUPPORT);
    mockCaller(40, AccountRole.ADMIN);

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
                new BigDecimal("2.50"),
                new BigDecimal("102.50"),
                "EGP",
                PaymentStatus.COMPLETED,
                null,
                null,
                Instant.now(),
                Instant.now()));

    mockMvc
        .perform(get("/api/v1/payments/101").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 30))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(101));

    mockMvc
        .perform(get("/api/v1/payments/101").header(HeaderCurrentUserProvider.CALLER_ID_HEADER, 40))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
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
