package com.paylink.biller.integration.electroco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.exception.BillerIntegrationException;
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
  void missingSigningSecretFailsClosed() {
    properties.getElectroco().setSigningSecret("");

    var result =
        adapter.submitPayment(payment(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertEquals(BillerOutcome.UNKNOWN, result.status());
  }

  @Test
  void v1IsRejectedBecauseNoSpecExists() {
    BillerRouting v1 =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v1", Duration.ofSeconds(5));

    BillerIntegrationException exception =
        assertThrows(BillerIntegrationException.class, () -> adapter.submitPayment(payment(), v1));

    assertEquals("ELECTROCO_API_VERSION_UNSUPPORTED", exception.getCode());
  }
}
