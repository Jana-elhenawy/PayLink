package com.paylink.biller.integration.electroco;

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
import com.paylink.biller.integration.http.SignatureUtil;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * ElectroCo REST/JSON adapter.
 *
 * <p>The v2 contract in the SRS specifies renamed fields, signed requests and piasters, but the
 * repository contains neither the v1 code nor the exact field names. Field names and outcome codes
 * are therefore configuration-driven; configured values in application-billers.yml belong to the
 * local mock only.
 */
@Component
@Profile("billers")
public class ElectroCoAdapter implements BillerAdapter {

  public static final String PROVIDER_CODE = "ELECTROCO";
  public static final String API_VERSION = "v2";

  private final BillerIntegrationProperties properties;
  private final ProviderHttpClient httpClient;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public ElectroCoAdapter(BillerIntegrationProperties properties, ProviderHttpClient httpClient) {
    this.properties = properties;
    this.httpClient = httpClient;
  }

  @Override
  public String providerCode() {
    return PROVIDER_CODE;
  }

  @Override
  public String apiVersion() {
    return API_VERSION;
  }

  @Override
  public boolean supports(BillerRouting routing) {
    return routing != null
        && PROVIDER_CODE.equalsIgnoreCase(routing.providerCode())
        && API_VERSION.equalsIgnoreCase(routing.apiVersion());
  }

  @Override
  public BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing) {
    if (command == null
        || command.accountIdentifier() == null
        || command.accountIdentifier().isBlank()) {
      return new BillerInquiryResult(
          command != null ? command.billerCode() : null,
          command != null ? command.serviceCode() : null,
          command != null ? command.accountIdentifier() : null,
          null,
          null,
          false,
          "INVALID_INPUT",
          "Account identifier is required for ElectroCo inquiry.");
    }
    try {
      requireV2(routing);
      BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
      ObjectNode body = objectMapper.createObjectNode();
      String account = command.accountIdentifier().trim();
      body.put(field(config, "account"), account);
      body.put(field(config, "reference"), "INQ-" + account);
      if (command.requestedAmount() != null) {
        if (command.requestedAmount().compareTo(BigDecimal.ZERO) <= 0
            || !hasAtMostTwoDecimals(command.requestedAmount())) {
          return new BillerInquiryResult(
              command.billerCode(),
              command.serviceCode(),
              command.accountIdentifier(),
              null,
              null,
              false,
              "INVALID_INPUT",
              "Requested amount must be positive and have at most two decimal places.");
        }
        body.put(amountField(config), toProviderAmount(config, command.requestedAmount()));
      }

      String response = postSigned(config, routing, config.getInquiryPath(), body);
      JsonNode json = parseResponse(response);
      if (json == null) {
        return new BillerInquiryResult(
            command.billerCode(),
            command.serviceCode(),
            command.accountIdentifier(),
            null,
            null,
            false,
            "BILLER_UNAVAILABLE",
            "ElectroCo inquiry response was empty or inconclusive.");
      }
      String status = text(json, config, "status");
      String amountText = text(json, config, "bill-amount");
      String errorCode = text(json, config, "error-code");
      String errorMessage = text(json, config, "error-message");
      String reference = text(json, config, "reference");

      if (config.getNotFoundValues().contains(status)) {
        return new BillerInquiryResult(
            command.billerCode(),
            command.serviceCode(),
            command.accountIdentifier(),
            null,
            reference,
            false,
            "BILL_NOT_FOUND",
            errorMessage);
      }
      if (config.getRefusedValues().contains(status)
          || (errorCode != null && config.getRefusedValues().contains(errorCode))) {
        return new BillerInquiryResult(
            command.billerCode(),
            command.serviceCode(),
            command.accountIdentifier(),
            null,
            reference,
            false,
            errorCode != null ? errorCode : status,
            errorMessage);
      }
      if (amountText == null) {
        return new BillerInquiryResult(
            command.billerCode(),
            command.serviceCode(),
            command.accountIdentifier(),
            null,
            reference,
            false,
            errorCode != null ? errorCode : "BILLER_UNAVAILABLE",
            errorMessage != null ? errorMessage : "ElectroCo returned no bill amount.");
      }
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          fromProviderAmount(config, amountText),
          reference,
          true,
          null,
          null);
    } catch (BillerIntegrationException ex) {
      // Configuration/version errors must preserve accurate codes rather than provider outages.
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          ex.getCode(),
          ex.getMessage());
    } catch (RestClientException
        | JsonProcessingException
        | NumberFormatException
        | ArithmeticException ex) {
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          "BILLER_UNAVAILABLE",
          "ElectroCo inquiry was inconclusive.");
    }
  }

  @Override
  public BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing) {
    if (command == null
        || command.paymentReference() == null
        || command.paymentReference().isBlank()
        || command.accountIdentifier() == null
        || command.accountIdentifier().isBlank()
        || command.amount() == null
        || command.amount().compareTo(BigDecimal.ZERO) <= 0
        || !hasAtMostTwoDecimals(command.amount())) {
      return new BillerPaymentResult(
          BillerOutcome.REFUSED,
          null,
          "INVALID_INPUT",
          "Valid payment reference, account identifier, and two-decimal amount are required.");
    }
    try {
      requireV2(routing);
      BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
      ObjectNode body = objectMapper.createObjectNode();
      body.put(field(config, "reference"), command.paymentReference());
      body.put(field(config, "account"), command.accountIdentifier().trim());
      body.put(amountField(config), toProviderAmount(config, command.amount()));

      String response = postSigned(config, routing, config.getPaymentPath(), body);
      JsonNode json = parseResponse(response);
      if (json == null) {
        return new BillerPaymentResult(
            BillerOutcome.UNKNOWN,
            null,
            "BILLER_UNAVAILABLE",
            "ElectroCo payment response was empty or inconclusive.");
      }
      return mapPayment(config, json);
    } catch (BillerIntegrationException ex) {
      // Configuration/version errors are not provider outages, and never definitive refusals.
      return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, ex.getCode(), ex.getMessage());
    } catch (RestClientException | JsonProcessingException ex) {
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, "BILLER_UNAVAILABLE", "ElectroCo outcome is unknown.");
    }
  }

  @Override
  public BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) {
    try {
      requireV2(routing);
      return BillerStatusResult.unknown(
          "ElectroCo v2 re-query endpoint is not specified in the repo.");
    } catch (BillerIntegrationException ex) {
      return new BillerStatusResult(
          BillerOutcome.UNKNOWN, null, ex.getCode(), ex.getMessage(), Instant.now());
    }
  }

  private BillerPaymentResult mapPayment(
      BillerIntegrationProperties.ElectroCo config, JsonNode json) {
    String status = text(json, config, "status");
    String reference = text(json, config, "reference");
    String errorCode = text(json, config, "error-code");
    String errorMessage = text(json, config, "error-message");
    if (config.getConfirmedValues().contains(status)) {
      return new BillerPaymentResult(BillerOutcome.CONFIRMED, reference, null, null);
    }
    if (config.getRefusedValues().contains(status)) {
      return new BillerPaymentResult(BillerOutcome.REFUSED, reference, errorCode, errorMessage);
    }
    return new BillerPaymentResult(
        BillerOutcome.UNKNOWN,
        reference,
        errorCode,
        errorMessage != null ? errorMessage : "ElectroCo returned an unmapped outcome.");
  }

  private String postSigned(
      BillerIntegrationProperties.ElectroCo config,
      BillerRouting routing,
      String path,
      ObjectNode body) {
    byte[] payload;
    try {
      payload = objectMapper.writeValueAsBytes(body);
    } catch (Exception ex) {
      throw new IllegalStateException("Unable to serialize ElectroCo request", ex);
    }
    if (config.getSigningSecret() == null || config.getSigningSecret().isBlank()) {
      throw new BillerIntegrationException(
          "ELECTROCO_SIGNING_SECRET_MISSING",
          "ELECTROCO_SIGNING_SECRET is not configured",
          HttpStatus.SERVICE_UNAVAILABLE);
    }
    String signature = SignatureUtil.hmacSha256Hex(config.getSigningSecret(), payload);
    try {
      return httpClient
          .client(routing)
          .post()
          .uri(path)
          .contentType(MediaType.APPLICATION_JSON)
          .header(config.getSignatureHeader(), signature)
          .body(payload)
          .retrieve()
          .body(String.class);
    } catch (RestClientResponseException ex) {
      String responseBody = ex.getResponseBodyAsString(StandardCharsets.UTF_8);
      // Only 4xx responses may carry definitive provider refusals/not-found contracts.
      // 5xx is transport/provider failure and must remain UNKNOWN even if body contains tokens.
      if (ex.getStatusCode().is4xxClientError() && !responseBody.isBlank()) {
        return responseBody;
      }
      // Preserve diagnostics without exposing secrets (status only; body may be sensitive).
      throw ex;
    }
  }

  private static void requireV2(BillerRouting routing) {
    if (routing == null || !API_VERSION.equalsIgnoreCase(routing.apiVersion())) {
      throw new BillerIntegrationException(
          "ELECTROCO_API_VERSION_UNSUPPORTED",
          "Only ElectroCo v2 is implemented; no v1 specification exists in the repository",
          HttpStatus.SERVICE_UNAVAILABLE);
    }
  }

  private static String field(BillerIntegrationProperties.ElectroCo config, String logicalName) {
    String value = config.getRequestFields().get(logicalName);
    if (value == null || value.isBlank()) {
      throw new BillerIntegrationException(
          "ELECTROCO_FIELD_CONFIG_MISSING",
          "Missing ElectroCo request field configuration: " + logicalName,
          HttpStatus.SERVICE_UNAVAILABLE);
    }
    return value;
  }

  private static String amountField(BillerIntegrationProperties.ElectroCo config) {
    return field(config, "amount");
  }

  private static boolean hasAtMostTwoDecimals(BigDecimal amount) {
    return amount.stripTrailingZeros().scale() <= 2;
  }

  private static long toProviderAmount(
      BillerIntegrationProperties.ElectroCo config, BigDecimal amount) {
    BigDecimal normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
    if ("PIASTERS".equalsIgnoreCase(config.getAmountUnit())) {
      return normalized.movePointRight(2).longValueExact();
    }
    throw new BillerIntegrationException(
        "ELECTROCO_AMOUNT_UNIT_UNSUPPORTED",
        "Unsupported ElectroCo amount unit: " + config.getAmountUnit(),
        HttpStatus.SERVICE_UNAVAILABLE);
  }

  private static BigDecimal fromProviderAmount(
      BillerIntegrationProperties.ElectroCo config, String raw) {
    BigDecimal value = new BigDecimal(raw.trim());
    return "PIASTERS".equalsIgnoreCase(config.getAmountUnit())
        ? value.movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY)
        : value.setScale(2, RoundingMode.UNNECESSARY);
  }

  private JsonNode parseResponse(String response) throws JsonProcessingException {
    if (response == null || response.isBlank()) {
      return null;
    }
    JsonNode json = objectMapper.readTree(response);
    return json == null || json.isMissingNode() || json.isNull() ? null : json;
  }

  private static String text(
      JsonNode json, BillerIntegrationProperties.ElectroCo config, String logicalName) {
    if (json == null || json.isMissingNode() || json.isNull()) {
      return null;
    }
    String fieldName = config.getResponseFields().get(logicalName);
    if (fieldName == null || fieldName.isBlank()) {
      return null;
    }
    JsonNode node = json.get(fieldName);
    return node == null || node.isNull() ? null : node.asText();
  }
}
