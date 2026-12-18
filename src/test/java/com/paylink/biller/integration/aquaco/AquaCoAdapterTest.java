package com.paylink.biller.integration.aquaco;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.contract.InquiryAmountCache;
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

class AquaCoAdapterTest {

  private BillerIntegrationProperties properties;
  private InquiryAmountCache cache;
  private AquaCoAdapter adapter;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    properties.getAquaco().setSoapPath("/soap");
    cache = new InquiryAmountCache();
    adapter = new AquaCoAdapter(properties, new ProviderHttpClient(), cache);
  }

  private BillerRouting routing(String baseUrl, Duration timeout) {
    return BillerTestFixtures.routing("AQUACO", baseUrl, "soap11", timeout);
  }

  private BillerInquiryCommand inquiry() {
    return new BillerInquiryCommand("AQUA", "WATER", "METER-1", new BigDecimal("200.00"));
  }

  private BillerPaymentCommand payment(String amount) {
    return new BillerPaymentCommand("PAY-1", "AQUA", "WATER", "METER-1", new BigDecimal(amount));
  }

  private static String soap(String status, String amount, String reference) {
    return soap(status, amount, reference, "", "");
  }

  private static String soap(
      String status, String amount, String reference, String errorCode, String errorMessage) {
    return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
        + "<soapenv:Body><Response>"
        + "<Status>"
        + status
        + "</Status>"
        + "<TransactionReference>"
        + reference
        + "</TransactionReference>"
        + "<AmountEgp>"
        + amount
        + "</AmountEgp>"
        + "<ErrorCode>"
        + errorCode
        + "</ErrorCode>"
        + "<ErrorMessage>"
        + errorMessage
        + "</ErrorMessage>"
        + "</Response></soapenv:Body></soapenv:Envelope>";
  }

  @Test
  void inquiryParsesSoapAmountAndSendsExpectedOperation() throws Exception {
    AtomicReference<String> request = new AtomicReference<>();
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange -> {
              request.set(LocalProviderServer.body(exchange));
              LocalProviderServer.respond(
                  exchange, 200, "text/xml", soap("CONFIRMED", "120.00", "AQUA-1"));
            })) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertTrue(result.billFound());
      assertEquals(new BigDecimal("120.00"), result.billAmount());
      assertEquals("AQUA-1", result.billerReference());
      assertTrue(request.get().contains("<aq:InquireBill>"));
      assertTrue(request.get().contains("<aq:AccountIdentifier>METER-1</aq:AccountIdentifier>"));
      assertFalse(request.get().contains("<aq:AmountEgp>"));
    }
  }

  @Test
  void inquiryRefusalIsNotBillFound() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "text/xml",
                    soap("INVALID_ACCOUNT", "0.00", "", "INVALID_ACCOUNT", "Bad account")))) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertFalse(result.billFound());
      assertEquals("INVALID_ACCOUNT", result.errorCode());
    }
  }

  @Test
  void paymentAboveCachedInquiredAmountIsDefinitivelyRefusedWithoutProviderCall() {
    cache.put("AQUA", "WATER", "METER-1", new BigDecimal("100.00"));

    var result =
        adapter.submitPayment(
            payment("150.00"), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertEquals(BillerOutcome.REFUSED, result.status());
    assertEquals("AMOUNT_ABOVE_BILL", result.errorCode());
  }

  @Test
  void cachedInquiryAmountIsFoundRegardlessOfCodeCasing() {
    cache.put("aqua", "water", "METER-1", new BigDecimal("100.00"));

    var result =
        adapter.submitPayment(
            new BillerPaymentCommand("PAY-1", "AQUA", "WATER", "METER-1", new BigDecimal("150.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));

    assertEquals(BillerOutcome.REFUSED, result.status());
    assertEquals("AMOUNT_ABOVE_BILL", result.errorCode());
  }

  @Test
  void definitiveConfirmedPaymentInvalidatesCachedInquiryAmount() throws Exception {
    cache.put("AQUA", "WATER", "METER-1", new BigDecimal("100.00"));
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "text/xml", soap("SUCCESS", "100.00", "AQUA-2")))) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.CONFIRMED, result.status());
      assertTrue(cache.find("AQUA", "WATER", "METER-1").isEmpty());
    }
  }

  @Test
  void definitiveRefusedPaymentInvalidatesCachedInquiryAmount() throws Exception {
    cache.put("AQUA", "WATER", "METER-1", new BigDecimal("100.00"));
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "text/xml",
                    "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                        + "<soapenv:Body><Response><Status>REFUSED</Status><ErrorCode>INVALID_ACCOUNT</ErrorCode>"
                        + "<ErrorMessage>Bad account</ErrorMessage><TransactionReference>AQUA-3</TransactionReference>"
                        + "</Response></soapenv:Body></soapenv:Envelope>"))) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("INVALID_ACCOUNT", result.errorCode());
      assertTrue(cache.find("AQUA", "WATER", "METER-1").isEmpty());
    }
  }

  @Test
  void unknownPaymentOutcomeKeepsCachedInquiryAmountForRetrySafety() throws Exception {
    cache.put("AQUA", "WATER", "METER-1", new BigDecimal("100.00"));
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "text/xml", soap("MAYBE", "100.00", "AQUA-2")))) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
      assertTrue(cache.find("AQUA", "WATER", "METER-1").isPresent());
    }
  }

  @Test
  void paymentSuccessIsConfirmed() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "text/xml", soap("SUCCESS", "100.00", "AQUA-2")))) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.CONFIRMED, result.status());
      assertEquals("AQUA-2", result.billerTransactionReference());
    }
  }

  @Test
  void paymentRefusalCodeIsDefinitive() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange,
                    200,
                    "text/xml",
                    soap("REFUSED", "100.00", "", "REFUSED", "Biller refused")))) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertEquals(BillerOutcome.REFUSED, result.status());
      assertEquals("REFUSED", result.errorCode());
    }
  }

  @Test
  void soapFaultAndMalformedXmlAreUnknown() throws Exception {
    String fault =
        "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
            + "<soapenv:Body><soapenv:Fault><faultcode>Server</faultcode></soapenv:Fault>"
            + "</soapenv:Body></soapenv:Envelope>";
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap", exchange -> LocalProviderServer.respond(exchange, 500, "text/xml", fault))) {
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange -> LocalProviderServer.respond(exchange, 200, "text/xml", "<not-envelope"))) {
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }
  }

  @Test
  void doctypeIsRejectedInsteadOfResolvingExternalEntities() throws Exception {
    String malicious =
        "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
            + soap("CONFIRMED", "100.00", "&xxe;");
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange -> LocalProviderServer.respond(exchange, 200, "text/xml", malicious))) {
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter
              .submitPayment(payment("100.00"), routing(server.baseUrl(), Duration.ofSeconds(5)))
              .status());
    }
  }

  @Test
  void statusQueryMapsKnownAndUnknownStates() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "text/xml", soap("CONFIRMED", "100.00", "AQUA-3")))) {
      var command = new BillerStatusCommand("PAY-1", "AQUA", "WATER", "METER-1", "AQUA-3");
      assertEquals(
          BillerOutcome.CONFIRMED,
          adapter.queryStatus(command, routing(server.baseUrl(), Duration.ofSeconds(5))).outcome());
    }

    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange ->
                LocalProviderServer.respond(
                    exchange, 200, "text/xml", soap("MAYBE", "100.00", "AQUA-3")))) {
      var command = new BillerStatusCommand("PAY-1", "AQUA", "WATER", "METER-1", "AQUA-3");
      assertEquals(
          BillerOutcome.UNKNOWN,
          adapter.queryStatus(command, routing(server.baseUrl(), Duration.ofSeconds(5))).outcome());
    }
  }

  @Test
  void timeoutIsUnknown() throws Exception {
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange -> {
              try {
                Thread.sleep(600);
              } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
              }
              LocalProviderServer.respond(
                  exchange, 200, "text/xml", soap("CONFIRMED", "1.00", "A"));
            })) {
      var result =
          adapter.submitPayment(
              payment("100.00"), routing(server.baseUrl(), Duration.ofMillis(100)));

      assertEquals(BillerOutcome.UNKNOWN, result.status());
    }
  }

  @Test
  void adapterInquiryWorksAgainstMockController() throws Exception {
    com.paylink.biller.mock.MockBillerController mockController =
        new com.paylink.biller.mock.MockBillerController(properties);
    try (LocalProviderServer server =
        new LocalProviderServer(
            "/soap",
            exchange -> {
              String requestBody = LocalProviderServer.body(exchange);
              var mockResponse = mockController.aquaCoSoap(requestBody, "SUCCESS");
              LocalProviderServer.respond(
                  exchange,
                  mockResponse.getStatusCode().value(),
                  mockResponse.getHeaders().getContentType().toString(),
                  mockResponse.getBody());
            })) {
      var result = adapter.inquire(inquiry(), routing(server.baseUrl(), Duration.ofSeconds(5)));

      assertTrue(result.billFound());
      assertEquals(new BigDecimal("120.00"), result.billAmount());
      assertEquals("MOCK-AQUA-1", result.billerReference());
    }
  }

  @Test
  void invalidLocalInputsAreRejectedWithoutCallingProvider() {
    var blankInquiry =
        adapter.inquire(
            new BillerInquiryCommand("AQUA", "WATER", "  ", null),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(blankInquiry.billFound());
    assertEquals("INVALID_INPUT", blankInquiry.errorCode());

    var blankRefPayment =
        adapter.submitPayment(
            new BillerPaymentCommand("  ", "AQUA", "WATER", "METER-1", new BigDecimal("10.00")),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.REFUSED, blankRefPayment.status());
    assertEquals("INVALID_INPUT", blankRefPayment.errorCode());

    var blankStatus =
        adapter.queryStatus(
            new BillerStatusCommand(" ", "AQUA", "WATER", "METER-1", "AQUA-1"),
            routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, blankStatus.outcome());
  }

  @Test
  void missingElementConfigAndRoutingPreserveConfigErrorCodes() {
    var nullRoutingResult = adapter.submitPayment(payment("10.00"), null);
    assertEquals(BillerOutcome.UNKNOWN, nullRoutingResult.status());
    assertEquals("AQUACO_ROUTING_MISSING", nullRoutingResult.errorCode());

    properties
        .getAquaco()
        .setRequestElements(new java.util.HashMap<>(properties.getAquaco().getRequestElements()));
    properties.getAquaco().getRequestElements().remove("account");
    var missingFieldInquiry =
        adapter.inquire(inquiry(), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertFalse(missingFieldInquiry.billFound());
    assertEquals("AQUACO_FIELD_CONFIG_MISSING", missingFieldInquiry.errorCode());

    var missingFieldPayment =
        adapter.submitPayment(
            payment("10.00"), routing("http://127.0.0.1:1", Duration.ofSeconds(5)));
    assertEquals(BillerOutcome.UNKNOWN, missingFieldPayment.status());
    assertEquals("AQUACO_FIELD_CONFIG_MISSING", missingFieldPayment.errorCode());
  }
}
