package com.paylink.biller.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.integration.http.SignatureUtil;
import com.paylink.biller.support.BillerTestFixtures;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;

class MockBillerControllerTest {

  private BillerIntegrationProperties properties;
  private MockBillerController controller;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    controller = new MockBillerController(properties);
  }

  @Test
  void controllerIsOnlyActiveWithMockProfile() {
    Profile profile = MockBillerController.class.getAnnotation(Profile.class);
    assertTrue(
        profile != null && java.util.Arrays.asList(profile.value()).contains("mock-billers"));
  }

  @Test
  void electroCoInquiryUsesConfiguredResponseFields() {
    byte[] request = "{\"meterNumber\":\"METER-1\"}".getBytes(StandardCharsets.UTF_8);

    var response = controller.electroCoInquiry(request, "SUCCESS");

    assertEquals(HttpStatus.OK, response.getStatusCode());
    assertTrue(response.getBody().contains("\"status\":\"CONFIRMED\""));
    assertTrue(response.getBody().contains("\"amountPiasters\":35000"));
  }

  @Test
  void electroCoScenariosAreConfigurableAndRepeatable() {
    assertEquals(HttpStatus.OK, controller.electroCoPayment("REFUSED").getStatusCode());
    assertTrue(controller.electroCoPayment("REFUSED").getBody().contains("REFUSED"));
    assertTrue(controller.electroCoPayment("UNKNOWN").getBody().contains("UNMAPPED_STATUS"));
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR, controller.electroCoPayment("ERROR").getStatusCode());
  }

  @Test
  void aquaCoScenariosReturnSoapEnvelopes() {
    String request =
        "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
            + "<soapenv:Body><aq:InquireBill xmlns:aq=\"http://paylink.local/mock/aquaco\">"
            + "<aq:AccountIdentifier>METER-1</aq:AccountIdentifier>"
            + "</aq:InquireBill></soapenv:Body></soapenv:Envelope>";

    String successBody = controller.aquaCoSoap(request, "SUCCESS").getBody();
    assertTrue(successBody.contains("<Status>CONFIRMED</Status>"));
    assertTrue(successBody.contains("<AmountEgp>120.00</AmountEgp>"), "body=" + successBody);
    assertTrue(
        controller.aquaCoSoap(request, "REFUSED").getBody().contains("<Status>REFUSED</Status>"));
    assertTrue(controller.aquaCoSoap(request, "SOAP_FAULT").getBody().contains("Fault"));
    assertTrue(
        controller.aquaCoSoap(request, "MALFORMED").getBody().contains("not-a-soap-envelope"));
  }

  @Test
  void topUpNetPaymentDefaultsToAccepted() {
    assertTrue(controller.topUpNetPayment(null).getBody().contains("\"status\":\"ACCEPTED\""));
    assertTrue(controller.topUpNetPayment("SUCCESS").getBody().contains("\"status\":\"SUCCESS\""));
  }

  @Test
  void nextCallbackGeneratesAValidSignedPayload() throws Exception {
    var response = controller.nextCallback("PAY-1", "SUCCESS", "EVENT-1");
    String body = response.getBody();

    assertTrue(body.contains("\"payload\""));
    assertTrue(body.contains("\"signature\""));
    assertTrue(body.contains("/api/v1/billers/callbacks/topupnet"));

    String payload =
        "{\"paymentReference\":\"PAY-1\",\"status\":\"SUCCESS\",\"eventId\":\"EVENT-1\"}";
    assertTrue(
        SignatureUtil.hmacSha256Hex(
                BillerTestFixtures.CALLBACK_SECRET, payload.getBytes(StandardCharsets.UTF_8))
            .equals(
                new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(body)
                    .get("signature")
                    .asText()));
  }
}
