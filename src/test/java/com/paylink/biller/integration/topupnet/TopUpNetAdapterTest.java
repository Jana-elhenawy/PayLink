package com.paylink.biller.integration.topupnet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.integration.http.ProviderHttpClient;
import com.paylink.biller.support.BillerTestFixtures;
import com.paylink.biller.support.LocalProviderServer;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopUpNetAdapterTest {

  private BillerIntegrationProperties properties;
  private TopUpNetAdapter adapter;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    properties.getTopupnet().setPaymentPath("/payment");
    properties.getTopupnet().setStatusPath("/status");
    adapter = new TopUpNetAdapter(properties, new ProviderHttpClient());
  }

  private BillerRouting routing(String baseUrl, Duration timeout) {
    return BillerTestFixtures.routing("TOPUPNET", baseUrl, "v1", timeout);
  }

  private BillerPaymentCommand payment() {
    return new BillerPaymentCommand(
        "PAY-1", "TOPUP", "MOBILE", "0100000000", new BigDecimal("50.00"));
  }

  private BillerStatusCommand statusCommand() {
    return new BillerStatusCommand("PAY-1", "TOPUP", "MOBILE", "0100000000", "TOP-1");
  }

  @Test
  void acceptedSubmissionRemainsPending() throws Exception {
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
                  "{\"status\":\"accepted\",\"transactionReference\":\"TOP-1\"}");
            })) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.ACCEPTED, result.status());
      assertEquals("TOP-1", result.billerTransactionReference());
      assertTrue(body.get().contains("\"paymentReference\":\"PAY-1\""));
      assertTrue(body.get().contains("\"amountEgp\":\"50.00\""));
    }
  }

  @Test
  void successAndFailureAreDefinitive() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "application/json", "{\"status\":\"SUCCESS\"}"))) {
      assertEquals(
          BillerOutcome.CONFIRMED,
          adapter
              .submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "application/json",
                    "{\"status\":\"FAILED\",\"errorCode\":\"BILLER_REJECTED\"}"))) {
      var result =
          adapter.submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)));
      assertEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("BILLER_REJECTED", result.errorCode());
    }
  }

  @Test
  void unmappedStatusAndMalformedResponseAreUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "application/json", "{\"status\":\"FUTURE_STATE\"}"))) {
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/payment",
            exchange ->
                LocalProviderServer.respond(exchange, 200, "application/json", "not-json"))) {
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment(), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }
  }

  @Test
  void statusQueryUsesNormalizedOutcome() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/status",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "application/json", "{\"status\":\"success\"}"))) {
      assertEquals(
          BillerOutcome.CONFIRMED,
          adapter
              .queryStatus(statusCommand(), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .outcome());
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
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment(), routing(server.baseUrl(), Duration.ofMillis(100)))
              .status());
    }
  }

  @Test
  void inquiryReturnsRequestedAmountWithoutProviderCall() {
    var result =
        adapter.inquire(
            new BillerInquiryCommand("TOPUP", "MOBILE", "0100000000", new BigDecimal("50.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertTrue(result.billFound());
    assertEquals(new BigDecimal("50.00"), result.billAmount());
  }

  @Test
  void inquiryRejectsMissingAmountAsInvalidInput() {
    var result =
        adapter.inquire(
            new BillerInquiryCommand("TOPUP", "MOBILE", "0100000000", null),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertFalse(result.billFound());
    assertEquals("INVALID_INPUT", result.errorCode());
  }

  @Test
  void paymentRejectsMissingAmountAsInvalidInput() {
    var result =
        adapter.submitPayment(
            new BillerPaymentCommand("PAY-1", "TOPUP", "MOBILE", "0100000000", null),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertEquals(BillerOutcome.REFUSED, result.status());
    assertEquals("INVALID_INPUT", result.errorCode());
  }

  @Test
  void inquiryAndPaymentRejectMoreThanTwoDecimals() {
    var badInquiry =
        adapter.inquire(
            new BillerInquiryCommand("TOPUP", "MOBILE", "0100000000", new BigDecimal("10.123")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(badInquiry.billFound());
    assertEquals("INVALID_INPUT", badInquiry.errorCode());

    var badPayment =
        adapter.submitPayment(
            new BillerPaymentCommand(
                "PAY-1", "TOPUP", "MOBILE", "0100000000", new BigDecimal("10.123")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.REFUSED, badPayment.status());
    assertEquals("INVALID_INPUT", badPayment.errorCode());
  }

  @Test
  void invalidInputsAndMissingConfigFailSafely() {
    var blankAccountInquiry =
        adapter.inquire(
            new BillerInquiryCommand("TOPUP", "MOBILE", " ", new BigDecimal("50.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(blankAccountInquiry.billFound());
    assertEquals("INVALID_INPUT", blankAccountInquiry.errorCode());

    var blankAccountPayment =
        adapter.submitPayment(
            new BillerPaymentCommand("PAY-1", "TOPUP", "MOBILE", "", new BigDecimal("50.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.REFUSED, blankAccountPayment.status());
    assertEquals("INVALID_INPUT", blankAccountPayment.errorCode());

    properties.getTopupnet().setPaymentReferenceField(" ");
    var missingConfigPayment =
        adapter.submitPayment(payment(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, missingConfigPayment.status());
    assertEquals("TOPUPNET_FIELD_CONFIG_MISSING", missingConfigPayment.errorCode());

    var blankRefStatus =
        adapter.queryStatus(
            new BillerStatusCommand(" ", "TOPUP", "MOBILE", "0100000000", "TOP-1"),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, blankRefStatus.outcome());
  }
}
