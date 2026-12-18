package com.paylink.biller.mock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.integration.http.SignatureUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Configurable in-process mock billers.
 *
 * <p>The controller is active only with the {@code mock-billers} profile, so it cannot be reached
 * in a normal deployment. It implements the project's local test scenarios only; it is not a claim
 * about any real provider's wire contract.
 */
@RestController
@RequestMapping("/mock")
@Profile("mock-billers")
@SecurityRequirements
@Tag(
    name = "Mock Billers",
    description =
        "In-process provider simulators enabled only with the mock-billers Spring profile; these endpoints are intended for local/test scenarios.")
public class MockBillerController {

  private static final String SCENARIO_HEADER = "X-Mock-Scenario";

  private final BillerIntegrationProperties properties;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public MockBillerController(BillerIntegrationProperties properties) {
    this.properties = properties;
  }

  @Operation(
      summary = "Simulate ElectroCo inquiry",
      description =
          "Accepts provider-format JSON and returns the configured mock inquiry result. X-Mock-Scenario can select local test cases. Available only with mock-billers profile.")
  @PostMapping(path = "/electroco/inquiry", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<String> electroCoInquiry(
      @RequestBody byte[] body,
      @Parameter(description = "Optional mock scenario such as REFUSED, ERROR, UNKNOWN, or TIMEOUT")
          @RequestHeader(name = SCENARIO_HEADER, required = false)
          String scenario) {
    scenario = effectiveScenario(scenario);
    applyDelay(scenario);
    JsonNode request = parse(body);
    BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
    if (is(scenario, "REFUSED")) {
      return json(HttpStatus.BAD_REQUEST, jsonError(config, "BILL_NOT_FOUND", "Unknown meter"));
    }
    if (is(scenario, "ERROR")) {
      return json(
          HttpStatus.INTERNAL_SERVER_ERROR, jsonError(config, "SERVER_ERROR", "Provider error"));
    }
    if (is(scenario, "UNKNOWN")) {
      return json(HttpStatus.OK, "{\"status\":\"UNMAPPED_STATUS\"}");
    }
    String accountField = config.getRequestFields().get("account");
    String reference =
        request != null && request.has(accountField) ? request.get(accountField).asText() : "METER";
    ObjectNode response = objectMapper.createObjectNode();
    response.put(config.getResponseFields().get("status"), "CONFIRMED");
    response.put(config.getResponseFields().get("reference"), "MOCK-" + reference);
    response.put(config.getResponseFields().get("bill-amount"), 35000);
    return json(HttpStatus.OK, write(response));
  }

  @Operation(
      summary = "Simulate ElectroCo payment",
      description =
          "Returns a mock provider payment result selected by optional X-Mock-Scenario. Available only with mock-billers profile.")
  @PostMapping(path = "/electroco/payment", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<String> electroCoPayment(
      @Parameter(description = "Optional mock scenario such as REFUSED, ERROR, UNKNOWN, or TIMEOUT")
          @RequestHeader(name = SCENARIO_HEADER, required = false)
          String scenario) {
    scenario = effectiveScenario(scenario);
    applyDelay(scenario);
    BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
    if (is(scenario, "REFUSED")) {
      return json(
          HttpStatus.OK,
          jsonError(config, first(config.getRefusedValues(), "REFUSED"), "Mock biller refusal"));
    }
    if (is(scenario, "ERROR")) {
      return json(
          HttpStatus.INTERNAL_SERVER_ERROR, jsonError(config, "SERVER_ERROR", "Provider error"));
    }
    if (is(scenario, "UNKNOWN")) {
      return json(HttpStatus.OK, "{\"status\":\"UNMAPPED_STATUS\"}");
    }
    ObjectNode response = objectMapper.createObjectNode();
    response.put(
        config.getResponseFields().get("status"), first(config.getConfirmedValues(), "SUCCESS"));
    response.put(config.getResponseFields().get("reference"), "MOCK-ELECTRO-1");
    return json(HttpStatus.OK, write(response));
  }

  @Operation(
      summary = "Simulate AquaCo SOAP operation",
      description =
          "Accepts a SOAP XML envelope and returns a mock SOAP XML response. Available only with mock-billers profile.")
  @PostMapping(path = "/aquaco/soap", consumes = MediaType.TEXT_XML_VALUE)
  public ResponseEntity<String> aquaCoSoap(
      @RequestBody String body,
      @Parameter(description = "Optional mock scenario such as MALFORMED, SOAP_FAULT, or REFUSED")
          @RequestHeader(name = SCENARIO_HEADER, required = false)
          String scenario) {
    scenario = effectiveScenario(scenario);
    applyDelay(scenario);
    BillerIntegrationProperties.AquaCo config = properties.getAquaco();
    if (is(scenario, "MALFORMED")) {
      return xml(HttpStatus.OK, "<not-a-soap-envelope");
    }
    if (is(scenario, "SOAP_FAULT")) {
      return xml(
          HttpStatus.INTERNAL_SERVER_ERROR,
          "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
              + "<soapenv:Body><soapenv:Fault><faultcode>Server</faultcode>"
              + "<faultstring>Mock SOAP fault</faultstring></soapenv:Fault></soapenv:Body>"
              + "</soapenv:Envelope>");
    }
    if (body == null || !body.contains("soapenv:Envelope")) {
      return xml(HttpStatus.OK, "<not-a-soap-envelope");
    }
    boolean inquiry = body.contains("<aq:" + config.getInquiryOperation());
    String status =
        is(scenario, "REFUSED")
            ? firstCsv(config.getRefusedCodes(), "REFUSED")
            : firstCsv(config.getSuccessCodes(), "CONFIRMED");
    String errorCode = is(scenario, "REFUSED") ? status : "";
    String errorMessage = is(scenario, "REFUSED") ? "Mock AquaCo refusal" : "";
    String amount = extractAmount(body);
    if (amount == null) {
      amount = inquiry ? "120.00" : "0.00";
    }
    String xml =
        "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
            + "<soapenv:Body><Response>"
            + element(config.getResponseElements().get("status"), status)
            + element(config.getResponseElements().get("reference"), "MOCK-AQUA-1")
            + element(config.getResponseElements().get("amount"), amount)
            + element(config.getResponseElements().get("error-code"), errorCode)
            + element(config.getResponseElements().get("error-message"), errorMessage)
            + "</Response></soapenv:Body></soapenv:Envelope>";
    return xml(HttpStatus.OK, xml);
  }

  private String extractAmount(String body) {
    String tag = properties.getAquaco().getRequestElements().get("amount");
    if (tag == null || tag.isBlank()) {
      return null;
    }
    String open = "<aq:" + tag + ">";
    String close = "</aq:" + tag + ">";
    int start = body.indexOf(open);
    int end = body.indexOf(close);
    if (start < 0 || end < 0 || end <= start + open.length()) {
      return null;
    }
    return body.substring(start + open.length(), end).trim();
  }

  @Operation(
      summary = "Simulate TopUpNet payment",
      description =
          "Returns a mock TopUpNet payment status selected by optional X-Mock-Scenario. Available only with mock-billers profile.")
  @PostMapping(path = "/topupnet/payment", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<String> topUpNetPayment(
      @Parameter(description = "Optional mock scenario such as SUCCESS, FAILED, or UNKNOWN")
          @RequestHeader(name = SCENARIO_HEADER, required = false)
          String scenario) {
    applyDelay(scenario);
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    String status = first(config.getAcceptedValues(), "ACCEPTED");
    if (is(scenario, "SUCCESS")) {
      status = first(config.getSuccessValues(), "SUCCESS");
    } else if (is(scenario, "FAILED")) {
      status = first(config.getFailedValues(), "FAILED");
    } else if (is(scenario, "UNKNOWN")) {
      status = "UNMAPPED_STATUS";
    }
    ObjectNode response = objectMapper.createObjectNode();
    response.put(config.getStatusField(), status);
    response.put("transactionReference", "MOCK-TOPUP-1");
    return json(HttpStatus.OK, write(response));
  }

  @Operation(
      summary = "Get mock TopUpNet status",
      description =
          "Returns the mock TopUpNet status selected by optional X-Mock-Scenario. Available only with mock-billers profile.")
  @GetMapping(path = "/topupnet/status", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<String> topUpNetStatus(
      @Parameter(description = "Optional mock scenario such as SUCCESS or FAILED")
          @RequestHeader(name = SCENARIO_HEADER, required = false)
          String scenario) {
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    String status = first(config.getAcceptedValues(), "ACCEPTED");
    if (is(scenario, "SUCCESS")) {
      status = first(config.getSuccessValues(), "SUCCESS");
    } else if (is(scenario, "FAILED")) {
      status = first(config.getFailedValues(), "FAILED");
    }
    ObjectNode response = objectMapper.createObjectNode();
    response.put(config.getStatusField(), status);
    return json(HttpStatus.OK, write(response));
  }

  @Operation(
      summary = "Generate mock TopUpNet callback",
      description =
          "Creates a signed callback payload and reports the provider callback path. Available only with mock-billers profile.")
  @GetMapping(path = "/topupnet/next-callback", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<String> nextCallback(
      @Parameter(
              description = "Payment reference to include in the generated callback",
              required = true)
          @RequestParam
          String reference,
      @Parameter(description = "Callback status", example = "SUCCESS")
          @RequestParam(defaultValue = "SUCCESS")
          String status,
      @Parameter(description = "Optional external event ID") @RequestParam(required = false)
          String eventId) {
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    ObjectNode payload = objectMapper.createObjectNode();
    payload.put(config.getPaymentReferenceField(), reference);
    payload.put(config.getStatusField(), status);
    payload.put(
        config.getEventIdField(),
        eventId != null ? eventId : "MOCK-EVENT-" + status + "-" + reference);
    String serialized = write(payload);
    String signature =
        SignatureUtil.hmacSha256Hex(
            config.getCallbackSecret(), serialized.getBytes(StandardCharsets.UTF_8));
    ObjectNode response = objectMapper.createObjectNode();
    response.put("payload", serialized);
    response.put("signature", signature);
    response.put("path", "/api/v1/billers/callbacks/topupnet");
    return json(HttpStatus.OK, write(response));
  }

  private String effectiveScenario(String headerScenario) {
    return (headerScenario != null && !headerScenario.isBlank())
        ? headerScenario
        : properties.getMock().getScenario();
  }

  private void applyDelay(String scenario) {
    long delay = properties.getMock().getDelayMillis();
    if (is(scenario, "TIMEOUT")) {
      delay = 15_000L;
    }
    if (delay > 0) {
      try {
        Thread.sleep(delay);
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      }
    }
  }

  private String jsonError(
      BillerIntegrationProperties.ElectroCo config, String code, String message) {
    ObjectNode response = objectMapper.createObjectNode();
    response.put(config.getResponseFields().get("status"), code);
    response.put(config.getResponseFields().get("error-code"), code);
    response.put(config.getResponseFields().get("error-message"), message);
    return write(response);
  }

  private String write(ObjectNode node) {
    try {
      return objectMapper.writeValueAsString(node);
    } catch (Exception ex) {
      throw new IllegalStateException("Unable to serialize mock response", ex);
    }
  }

  private JsonNode parse(byte[] body) {
    try {
      return objectMapper.readTree(body);
    } catch (Exception ex) {
      return null;
    }
  }

  private static ResponseEntity<String> json(HttpStatus status, String body) {
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
  }

  private static ResponseEntity<String> xml(HttpStatus status, String body) {
    return ResponseEntity.status(status).contentType(MediaType.TEXT_XML).body(body);
  }

  private static String element(String name, String value) {
    return "<" + name + ">" + value + "</" + name + ">";
  }

  private static boolean is(String actual, String expected) {
    return actual != null && expected.equalsIgnoreCase(actual.trim());
  }

  private static String first(java.util.List<String> values, String fallback) {
    return values.isEmpty() ? fallback : values.get(0);
  }

  private static String firstCsv(String csv, String fallback) {
    return java.util.Arrays.stream(csv.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .findFirst()
        .orElse(fallback)
        .toUpperCase(Locale.ROOT);
  }
}
