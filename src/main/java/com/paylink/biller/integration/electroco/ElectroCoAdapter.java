package com.paylink.biller.integration.electroco;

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
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/**
 * ElectroCo REST/JSON adapter.
 *
 * <p>The v2 contract in the SRS specifies renamed fields, signed requests and piasters, but the
 * repository contains neither the v1 code nor the exact field names. Field names and outcome codes
 * are therefore configuration-driven; configured values in application-billers.yml belong to the
 * local mock only.
 */
@Component
public class ElectroCoAdapter implements BillerAdapter {

  public static final String PROVIDER_CODE = "ELECTROCO";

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
  public BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing) {
    requireV2(routing);
    BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
    ObjectNode body = objectMapper.createObjectNode();
    body.put(field(config, "account"), command.accountIdentifier().trim());
    body.put(field(config, "reference"), "INQ-" + command.accountIdentifier().trim());
    body.put(
        amountField(config, command.requestedAmount()),
        toProviderAmount(config, command.requestedAmount()));

    try {
      String response = postSigned(config, routing, config.getInquiryPath(), body);
      JsonNode json = objectMapper.readTree(response);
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
    } catch (Exception ex) {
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
    requireV2(routing);
    BillerIntegrationProperties.ElectroCo config = properties.getElectroco();
    ObjectNode body = objectMapper.createObjectNode();
    body.put(field(config, "reference"), command.paymentReference());
    body.put(field(config, "account"), command.accountIdentifier().trim());
    body.put(amountField(config, command.amount()), toProviderAmount(config, command.amount()));

    try {
      String response = postSigned(config, routing, config.getPaymentPath(), body);
      return mapPayment(config, objectMapper.readTree(response));
    } catch (Exception ex) {
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, "BILLER_UNAVAILABLE", "ElectroCo outcome is unknown.");
    }
  }

  @Override
  public BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) {
    requireV2(routing);
    return BillerStatusResult.unknown(
        "ElectroCo v2 re-query endpoint is not specified in the repo.");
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
          org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
    }
    String signature = SignatureUtil.hmacSha256Hex(config.getSigningSecret(), payload);
    return httpClient
        .client(routing)
        .post()
        .uri(path)
        .contentType(MediaType.APPLICATION_JSON)
        .header(config.getSignatureHeader(), signature)
        .body(payload)
        .retrieve()
        .body(String.class);
  }

  private static void requireV2(BillerRouting routing) {
    if (!"v2".equalsIgnoreCase(routing.apiVersion())) {
      throw new BillerIntegrationException(
          "ELECTROCO_API_VERSION_UNSUPPORTED",
          "Only ElectroCo v2 is implemented; no v1 specification exists in the repository",
          org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
    }
  }

  private static String field(BillerIntegrationProperties.ElectroCo config, String logicalName) {
    String value = config.getRequestFields().get(logicalName);
    if (value == null || value.isBlank()) {
      throw new BillerIntegrationException(
          "ELECTROCO_FIELD_CONFIG_MISSING",
          "Missing ElectroCo request field configuration: " + logicalName,
          org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
    }
    return value;
  }

  private static String amountField(
      BillerIntegrationProperties.ElectroCo config, BigDecimal amount) {
    return field(config, "amount");
  }

  private static long toProviderAmount(
      BillerIntegrationProperties.ElectroCo config, BigDecimal amount) {
    BigDecimal normalized = amount.setScale(2);
    if ("PIASTERS".equalsIgnoreCase(config.getAmountUnit())) {
      return normalized.movePointRight(2).longValueExact();
    }
    throw new BillerIntegrationException(
        "ELECTROCO_AMOUNT_UNIT_UNSUPPORTED",
        "Unsupported ElectroCo amount unit: " + config.getAmountUnit(),
        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
  }

  private static BigDecimal fromProviderAmount(
      BillerIntegrationProperties.ElectroCo config, String raw) {
    BigDecimal value = new BigDecimal(raw.trim());
    return "PIASTERS".equalsIgnoreCase(config.getAmountUnit())
        ? value.movePointLeft(2).setScale(2)
        : value.setScale(2);
  }

  private static String text(
      JsonNode json, BillerIntegrationProperties.ElectroCo config, String logicalName) {
    String fieldName = config.getResponseFields().get(logicalName);
    JsonNode node = fieldName == null ? null : json.get(fieldName);
    return node == null || node.isNull() ? null : node.asText();
  }
}
