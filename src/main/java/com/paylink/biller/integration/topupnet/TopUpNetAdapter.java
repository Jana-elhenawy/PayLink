package com.paylink.biller.integration.topupnet;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.contract.BillerStatusResult;
import com.paylink.biller.exception.BillerIntegrationException;
import com.paylink.biller.integration.http.ProviderHttpClient;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/** TopUpNet REST/JSON submit adapter. ACCEPTED is pending, never Completed. */
@Component
@Profile("billers")
public class TopUpNetAdapter implements BillerAdapter {

  public static final String PROVIDER_CODE = "TOPUPNET";

  private final BillerIntegrationProperties properties;
  private final ProviderHttpClient httpClient;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public TopUpNetAdapter(BillerIntegrationProperties properties, ProviderHttpClient httpClient) {
    this.properties = properties;
    this.httpClient = httpClient;
  }

  @Override
  public String providerCode() {
    return PROVIDER_CODE;
  }

  @Override
  public BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing) {
    if (command == null
        || command.accountIdentifier() == null
        || command.accountIdentifier().isBlank()
        || command.requestedAmount() == null
        || command.requestedAmount().compareTo(BigDecimal.ZERO) <= 0
        || command.requestedAmount().stripTrailingZeros().scale() > 2) {
      return new BillerInquiryResult(
          command != null ? command.billerCode() : null,
          command != null ? command.serviceCode() : null,
          command != null ? command.accountIdentifier() : null,
          null,
          null,
          false,
          "INVALID_INPUT",
          "Account identifier and positive two-decimal amount are required.");
    }
    return new BillerInquiryResult(
        command.billerCode(),
        command.serviceCode(),
        command.accountIdentifier().trim(),
        command.requestedAmount().setScale(2, RoundingMode.UNNECESSARY),
        null,
        true,
        null,
        null);
  }

  @Override
  public BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing) {
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    if (command == null
        || command.paymentReference() == null
        || command.paymentReference().isBlank()
        || command.accountIdentifier() == null
        || command.accountIdentifier().isBlank()
        || command.amount() == null
        || command.amount().compareTo(BigDecimal.ZERO) <= 0
        || command.amount().stripTrailingZeros().scale() > 2) {
      return new BillerPaymentResult(
          BillerOutcome.REFUSED,
          null,
          "INVALID_INPUT",
          "Valid payment reference, account identifier, and two-decimal amount are required.");
    }
    try {
      requireRoutingAndFieldConfig(routing, config);
      ObjectNode body = objectMapper.createObjectNode();
      body.put(config.getPaymentReferenceField(), command.paymentReference().trim());
      body.put("accountIdentifier", command.accountIdentifier().trim());
      body.put("amountEgp", command.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
      String response =
          httpClient
              .client(routing)
              .post()
              .uri(config.getPaymentPath())
              .contentType(MediaType.APPLICATION_JSON)
              .body(objectMapper.writeValueAsBytes(body))
              .retrieve()
              .body(String.class);
      return map(config, response);
    } catch (BillerIntegrationException ex) {
      return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, ex.getCode(), ex.getMessage());
    } catch (RestClientException | JsonProcessingException | IllegalArgumentException ex) {
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, "BILLER_UNAVAILABLE", "TopUpNet outcome is unknown.");
    }
  }

  @Override
  public BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) {
    if (command == null
        || command.paymentReference() == null
        || command.paymentReference().isBlank()) {
      return BillerStatusResult.unknown("Payment reference is required for TopUpNet status query.");
    }
    BillerIntegrationProperties.TopUpNet config = properties.getTopupnet();
    try {
      requireRoutingAndFieldConfig(routing, config);
      String response =
          httpClient
              .client(routing)
              .get()
              .uri(
                  uriBuilder ->
                      uriBuilder
                          .path(config.getStatusPath())
                          .queryParam(
                              config.getPaymentReferenceField(),
                              command.paymentReference().trim())
                          .build())
              .retrieve()
              .body(String.class);
      BillerPaymentResult mapped = map(config, response);
      return new BillerStatusResult(
          mapped.status(),
          mapped.billerTransactionReference(),
          mapped.errorCode(),
          mapped.errorMessage(),
          Instant.now());
    } catch (BillerIntegrationException ex) {
      return new BillerStatusResult(
          BillerOutcome.UNKNOWN, null, ex.getCode(), ex.getMessage(), Instant.now());
    } catch (RestClientException | IllegalArgumentException ex) {
      return BillerStatusResult.unknown("TopUpNet status could not be determined.");
    }
  }

  private static void requireRoutingAndFieldConfig(
      BillerRouting routing, BillerIntegrationProperties.TopUpNet config) {
    if (routing == null) {
      throw new BillerIntegrationException(
          "TOPUPNET_ROUTING_MISSING",
          "TopUpNet routing configuration is missing.",
          HttpStatus.SERVICE_UNAVAILABLE);
    }
    if (config.getPaymentReferenceField() == null || config.getPaymentReferenceField().isBlank()) {
      throw new BillerIntegrationException(
          "TOPUPNET_FIELD_CONFIG_MISSING",
          "Missing TopUpNet payment-reference-field configuration.",
          HttpStatus.SERVICE_UNAVAILABLE);
    }
  }

  private BillerPaymentResult map(BillerIntegrationProperties.TopUpNet config, String response) {
    JsonNode json;
    try {
      json = objectMapper.readTree(response);
    } catch (Exception ex) {
      throw new IllegalArgumentException("Malformed TopUpNet response", ex);
    }
    String status = text(json, config.getStatusField());
    String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
    String reference = text(json, "transactionReference");
    String errorCode = text(json, "errorCode");
    String errorMessage = text(json, "errorMessage");
    if (config.getAcceptedValues().contains(normalized)) {
      return new BillerPaymentResult(BillerOutcome.ACCEPTED, reference, null, null);
    }
    if (config.getSuccessValues().contains(normalized)) {
      return new BillerPaymentResult(BillerOutcome.CONFIRMED, reference, null, null);
    }
    if (config.getFailedValues().contains(normalized)) {
      return new BillerPaymentResult(BillerOutcome.REFUSED, reference, errorCode, errorMessage);
    }
    return new BillerPaymentResult(
        BillerOutcome.UNKNOWN, reference, errorCode, "TopUpNet returned an unmapped outcome.");
  }

  private static String text(JsonNode json, String field) {
    JsonNode node = json == null ? null : json.get(field);
    return node == null || node.isNull() ? null : node.asText();
  }
}
