package com.paylink.biller.integration.electroco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.integration.http.ProviderHttpClient;
import com.paylink.biller.integration.http.SignatureUtil;
import com.paylink.biller.support.BillerTestFixtures;
import com.paylink.biller.support.LocalProviderServer;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ElectroCoAdapterTest {

  private BillerIntegrationProperties properties;
  private ElectroCoAdapter adapter;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    properties.getElectroco().setInquiryPath("/inquiry");
    properties.getElectroco().setPaymentPath("/payment");
    adapter = new ElectroCoAdapter(properties, new ProviderHttpClient());
  }

  private BillerRouting routing(String baseUrl, Duration timeout) {
    return BillerTestFixtures.routing("ELECTROCO", baseUrl, "v2", timeout);
  }

  private BillerInquiryCommand inquiry() {
    return new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("100.00"));
  }

  private BillerPaymentCommand payment() {
    return new BillerPaymentCommand(
        "PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("125.00"));
  }

  @Test
  void inquiryUsesPiastersAndSignedRequestAndConvertsExactAmount() throws Exception {
    AtomicReference<String> body = new AtomicReference<>();
    AtomicReference<String> signature = new AtomicReference<>();
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange -> {
              body.set(LocalProviderServer.body(exchange));
              signature.set(exchange.getRequestHeaders().getFirst("X-Signature"));
              LocalProviderServer.respond(
                  exchange,
                  200,
                  "application/json",
                  "{\"status\":\"CONFIRMED\",\"transactionReference\":\"BILL-1\",\"amountPiasters\":35000}");
            })) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertTrue(result.billFound());
      assertEquals(new BigDecimal("350.00"), result.billAmount());
      assertEquals("BILL-1", result.billerReference());
      assertTrue(body.get().contains("\"meterNumber\":\"METER-1\""));
      assertTrue(body.get().contains("\"amountPiasters\":10000"));
      assertEquals(
          SignatureUtil.hmacSha256Hex(
              BillerTestFixtures.SIGNING_SECRET, body.get().getBytes(StandardCharsets.UTF_8)),
          signature.get());
    }
  }

  @Test
  void inquirySupportsNullRequestedAmountWithoutSendingAmountField() throws Exception {
    AtomicReference<String> body = new AtomicReference<>();
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange -> {
              body.set(LocalProviderServer.body(exchange));
              LocalProviderServer.respond(
                  exchange,
                  200,
                  "application/json",
                  "{\"status\":\"CONFIRMED\",\"transactionReference\":\"BILL-2\",\"amountPiasters\":35000}");
            })) {
      var result =
          adapter.inquire(
              new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", null),
              routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertTrue(result.billFound());
      assertEquals(new BigDecimal("350.00"), result.billAmount());
      assertTrue(body.get().contains("\"meterNumber\":\"METER-1\""));
      assertFalse(body.get().contains("amountPiasters"));
    }
  }

  @Test
  void inquiryMapsDefinitiveNotFound() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "application/json",
                    "{\"status\":\"BILL_NOT_FOUND\",\"errorMessage\":\"Unknown meter\"}"))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("BILL_NOT_FOUND", result.errorCode());
      assertEquals("Unknown meter", result.errorMessage());
    }
  }

  @Test
  void confirmedPaymentIsDefinitive() throws Exception {
    AtomicReference<String> body = new AtomicReference<>();
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> {
              body.set(LocalProviderServer.body(exchange));
              LocalProviderServer.respond(
                  exchange,
                  200,
                  "application/json",
                  "{\"status\":\"CONFIRMED\",\"transactionReference\":\"ELECTRO-9\"}");
            })) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.CONFIRMED, result.status());
      assertEquals("ELECTRO-9", result.billerTransactionReference());
      assertTrue(body.get().contains("\"amountPiasters\":12500"));
    }
  }

  @Test
  void refusedPaymentIsDefinitiveRefusal() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "application/json",
                    "{\"status\":\"DECLINED\",\"errorCode\":\"INSUFFICIENT_CREDIT\",\"errorMessage\":\"Credit limit\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("INSUFFICIENT_CREDIT", result.errorCode());
      assertEquals("Credit limit", result.errorMessage());
    }
  }

  @Test
  void structuredHttp4xxRefusalIsParsedAsDefinitiveRefusal() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    400,
                    "application/json",
                    "{\"status\":\"DECLINED\",\"errorCode\":\"INSUFFICIENT_CREDIT\",\"errorMessage\":\"Credit limit\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("INSUFFICIENT_CREDIT", result.errorCode());
      assertEquals("Credit limit", result.errorMessage());
    }
  }

  @Test
  void http5xxWithEmptyBodyIsUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> LocalProviderServer.respond(exchange, 500, "text/plain", ""))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void http5xxContainingRefusalLikeTokenIsUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    500,
                    "application/json",
                    "{\"status\":\"DECLINED\",\"errorCode\":\"INSUFFICIENT_CREDIT\",\"errorMessage\":\"Credit limit\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      // Must not become definitive refusal because 5xx is transport/provider failure.
      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void http5xxWithOrdinaryErrorBodyIsUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 503, "application/json", "{\"message\":\"upstream unavailable\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void structuredHttp4xxBillNotFoundIsParsedAsDefinitiveNotFound() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    400,
                    "application/json",
                    "{\"status\":\"BILL_NOT_FOUND\",\"errorMessage\":\"Unknown meter\"}"))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("BILL_NOT_FOUND", result.errorCode());
      assertEquals("Unknown meter", result.errorMessage());
    }
  }

  @Test
  void unmappedResponseIsUnknownNotRefusal() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "application/json", "{\"status\":\"SOMETHING_NEW\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
    }
  }

  @Test
  void timeoutIsUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> {
              try {
                Thread.sleep(600);
              } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
              }
              LocalProviderServer.respond(exchange, 200, "application/json", "{}");
            })) {
      var start = System.nanoTime();
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofMillis(100)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() < 1000);
    }
  }

  @Test
  void missingSigningSecretFailsClosedWithConfigErrorCode() {
    properties.getElectroco().setSigningSecret("");

    var result =
        adapter.submitPayment(payment(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertEquals(BillerOutcome.UNKNOWN, result.status());
    assertEquals("ELECTROCO_SIGNING_SECRET_MISSING", result.errorCode());
  }

  @Test
  void missingFieldConfigAndUnsupportedAmountUnitPreserveConfigCodes() {
    properties.getElectroco().setRequestFields(java.util.Map.of("reference", "paymentReference"));

    var inquiryResult =
        adapter.inquire(inquiry(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(inquiryResult.billFound());
    assertEquals("ELECTROCO_FIELD_CONFIG_MISSING", inquiryResult.errorCode());

    var paymentResult =
        adapter.submitPayment(payment(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, paymentResult.status());
    assertEquals("ELECTROCO_FIELD_CONFIG_MISSING", paymentResult.errorCode());

    properties = BillerTestFixtures.properties();
    properties.getElectroco().setAmountUnit("USD");
    adapter = new ElectroCoAdapter(properties, new ProviderHttpClient());

    var unitResult =
        adapter.submitPayment(payment(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, unitResult.status());
    assertEquals("ELECTROCO_AMOUNT_UNIT_UNSUPPORTED", unitResult.errorCode());
  }

  @Test
  void invalidLocalInputsAreRejectedWithoutCallingProvider() {
    var blankAccount =
        adapter.inquire(
            new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "   ", null),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(blankAccount.billFound());
    assertEquals("INVALID_INPUT", blankAccount.errorCode());

    var badInquiryScale =
        adapter.inquire(
            new BillerInquiryCommand(
                "ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("10.123")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(badInquiryScale.billFound());
    assertEquals("INVALID_INPUT", badInquiryScale.errorCode());

    var badPaymentScale =
        adapter.submitPayment(
            new BillerPaymentCommand(
                "PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("10.123")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.REFUSED, badPaymentScale.status());
    assertEquals("INVALID_INPUT", badPaymentScale.errorCode());
  }

  @Test
  void malformedJsonResponseOn2xxAnd4xxIsInconclusive() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> LocalProviderServer.respond(exchange, 400, "application/json", "{bad"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));
      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange -> LocalProviderServer.respond(exchange, 200, "application/json", "{bad"))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));
      assertFalse(result.billFound());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void emptyOrBlankInquiryResponseIsInconclusive() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry", exchange -> LocalProviderServer.respond(exchange, 200, "text/plain", ""))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
      assertTrue(result.errorMessage().contains("inconclusive"));
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange -> LocalProviderServer.respond(exchange, 200, "application/json", "   "))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void emptyOrBlankPaymentResponseIsUnknownNotRefused() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment", exchange -> LocalProviderServer.respond(exchange, 200, "text/plain", ""))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
      assertTrue(result.errorMessage().contains("inconclusive"));
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> LocalProviderServer.respond(exchange, 200, "application/json", "   "))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertNotEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void jsonNullResponseIsInconclusive() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/inquiry",
            exchange -> LocalProviderServer.respond(exchange, 200, "application/json", "null"))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange -> LocalProviderServer.respond(exchange, 200, "application/json", "null"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertNotEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    }
  }

  @Test
  void v1IsRejectedBecauseNoSpecExists() {
    BillerRouting v1 =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v1", Duration.ofSeconds(5));

    var paymentResult = adapter.submitPayment(payment(), v1);
    assertEquals(BillerOutcome.UNKNOWN, paymentResult.status());
    assertEquals("ELECTROCO_API_VERSION_UNSUPPORTED", paymentResult.errorCode());

    var inquiryResult =
        adapter.inquire(
            new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", null), v1);
    assertFalse(inquiryResult.billFound());
    assertEquals("ELECTROCO_API_VERSION_UNSUPPORTED", inquiryResult.errorCode());

    var statusResult =
        adapter.queryStatus(
            new BillerStatusCommand("PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", "REF-1"), v1);
    assertEquals(BillerOutcome.UNKNOWN, statusResult.outcome());
    assertEquals("ELECTROCO_API_VERSION_UNSUPPORTED", statusResult.errorCode());
  }

  @Test
  void supportsOnlyV2Routing() {
    BillerRouting v1 =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v1", Duration.ofSeconds(5));
    BillerRouting v2 =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v2", Duration.ofSeconds(5));
    BillerRouting other =
        BillerTestFixtures.routing("AQUACO", "http://localhost", "v2", Duration.ofSeconds(5));

    assertFalse(adapter.supports(v1));
    assertTrue(adapter.supports(v2));
    assertFalse(adapter.supports(other));
  }

  @Test
  void nonPositiveRequestedAmountIsRejectedWithoutCallingProvider() {
    var zeroInquiry =
        adapter.inquire(
            new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", BigDecimal.ZERO),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(zeroInquiry.billFound());
    assertEquals("INVALID_INPUT", zeroInquiry.errorCode());

    var negativeInquiry =
        adapter.inquire(
            new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("-5.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(negativeInquiry.billFound());
    assertEquals("INVALID_INPUT", negativeInquiry.errorCode());
  }
}
