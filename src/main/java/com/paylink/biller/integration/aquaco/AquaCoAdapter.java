package com.paylink.biller.integration.aquaco;

import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.contract.BillerStatusResult;
import com.paylink.biller.contract.InquiryAmountCache;
import com.paylink.biller.integration.http.ProviderHttpClient;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.xml.parsers.DocumentBuilderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/**
 * AquaCo SOAP/XML adapter.
 *
 * <p>SOAP element names and code lists are configurable because the repository does not contain the
 * provider contract. Defaults in application-billers.yml are for the local mock only.
 */
@Component
@Profile("billers")
public class AquaCoAdapter implements BillerAdapter {

  public static final String PROVIDER_CODE = "AQUACO";

  private static final Logger log = LoggerFactory.getLogger(AquaCoAdapter.class);

  private final BillerIntegrationProperties properties;
  private final ProviderHttpClient httpClient;
  private final InquiryAmountCache inquiryAmountCache;

  public AquaCoAdapter(
      BillerIntegrationProperties properties,
      ProviderHttpClient httpClient,
      InquiryAmountCache inquiryAmountCache) {
    this.properties = properties;
    this.httpClient = httpClient;
    this.inquiryAmountCache = inquiryAmountCache;
  }

  @Override
  public String providerCode() {
    return PROVIDER_CODE;
  }

  @Override
  public BillerInquiryResult inquire(BillerInquiryCommand command, BillerRouting routing) {
    BillerIntegrationProperties.AquaCo config = properties.getAquaco();
    String request =
        soapRequest(
            config,
            config.getInquiryOperation(),
            element(config, "account", command.accountIdentifier()));
    try {
      Document response = parse(send(routing, config, request));
      if (hasFault(response)) {
        return notFoundResult(command, "AQUACO_SOAP_FAULT", "AquaCo SOAP fault during inquiry.");
      }
      String status = value(response, config, "status");
      String amount = value(response, config, "amount");
      String errorCode = value(response, config, "error-code");
      String errorMessage = value(response, config, "error-message");
      String reference = value(response, config, "reference");
      if (codes(config.getNotFoundCodes()).contains(upper(status))
          || codes(config.getRefusedCodes()).contains(upper(status))) {
        return notFoundResult(command, errorCode != null ? errorCode : status, errorMessage);
      }
      if (amount == null) {
        return notFoundResult(command, "BILLER_UNAVAILABLE", "AquaCo returned no inquired amount.");
      }
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          new BigDecimal(amount).setScale(2, RoundingMode.UNNECESSARY),
          reference,
          true,
          null,
          null);
    } catch (RuntimeException ex) {
      log.warn("AquaCo inquiry was inconclusive: {}", ex.getMessage());
      return notFoundResult(command, "BILLER_UNAVAILABLE", "AquaCo inquiry was inconclusive.");
    }
  }

  @Override
  public BillerPaymentResult submitPayment(BillerPaymentCommand command, BillerRouting routing) {
    BillerIntegrationProperties.AquaCo config = properties.getAquaco();
    if (command.amount() == null
        || command.amount().compareTo(BigDecimal.ZERO) <= 0
        || command.amount().stripTrailingZeros().scale() > 2) {
      return new BillerPaymentResult(
          BillerOutcome.REFUSED,
          null,
          "INVALID_INPUT",
          "Positive two-decimal payment amount is required.");
    }
    Optional<BigDecimal> inquired =
        inquiryAmountCache.find(
            command.billerCode(), command.serviceCode(), command.accountIdentifier());
    if (inquired.isPresent() && command.amount().compareTo(inquired.get()) > 0) {
      return new BillerPaymentResult(
          BillerOutcome.REFUSED,
          null,
          "AMOUNT_ABOVE_BILL",
          "Payment amount exceeds the inquired AquaCo bill.");
    }

    String request =
        soapRequest(
            config,
            config.getPaymentOperation(),
            element(config, "reference", command.paymentReference())
                + element(config, "account", command.accountIdentifier())
                + element(
                    config,
                    "amount",
                    command.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString()));
    try {
      Document response = parse(send(routing, config, request));
      if (hasFault(response)) {
        return new BillerPaymentResult(
            BillerOutcome.UNKNOWN, null, "AQUACO_SOAP_FAULT", "AquaCo SOAP fault is inconclusive.");
      }
      String status = value(response, config, "status");
      String errorCode = value(response, config, "error-code");
      String errorMessage = value(response, config, "error-message");
      String reference = value(response, config, "reference");
      if (codes(config.getSuccessCodes()).contains(upper(status))) {
        inquiryAmountCache.remove(
            command.billerCode(), command.serviceCode(), command.accountIdentifier());
        return new BillerPaymentResult(BillerOutcome.CONFIRMED, reference, null, null);
      }
      if (codes(config.getRefusedCodes()).contains(upper(status))
          || codes(config.getRefusedCodes()).contains(upper(errorCode))) {
        inquiryAmountCache.remove(
            command.billerCode(), command.serviceCode(), command.accountIdentifier());
        return new BillerPaymentResult(BillerOutcome.REFUSED, reference, errorCode, errorMessage);
      }
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN,
          reference,
          errorCode,
          errorMessage != null ? errorMessage : "AquaCo returned an unmapped outcome.");
    } catch (RuntimeException ex) {
      log.warn("AquaCo payment was inconclusive: {}", ex.getMessage());
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, "BILLER_UNAVAILABLE", "AquaCo outcome is unknown.");
    }
  }

  @Override
  public BillerStatusResult queryStatus(BillerStatusCommand command, BillerRouting routing) {
    BillerIntegrationProperties.AquaCo config = properties.getAquaco();
    String request =
        soapRequest(
            config,
            config.getStatusOperation(),
            element(config, "reference", command.paymentReference()));
    try {
      Document response = parse(send(routing, config, request));
      if (hasFault(response)) {
        return BillerStatusResult.unknown("AquaCo SOAP fault during status query.");
      }
      String status = value(response, config, "status");
      String errorCode = value(response, config, "error-code");
      String errorMessage = value(response, config, "error-message");
      BillerOutcome outcome =
          codes(config.getSuccessCodes()).contains(upper(status))
              ? BillerOutcome.CONFIRMED
              : codes(config.getRefusedCodes()).contains(upper(status))
                  ? BillerOutcome.REFUSED
                  : BillerOutcome.UNKNOWN;
      return new BillerStatusResult(
          outcome, value(response, config, "reference"), errorCode, errorMessage, Instant.now());
    } catch (RuntimeException ex) {
      return BillerStatusResult.unknown("AquaCo status query failed.");
    }
  }

  private String send(
      BillerRouting routing, BillerIntegrationProperties.AquaCo config, String request) {
    String response =
        httpClient
            .client(routing)
            .post()
            .uri(config.getSoapPath())
            .contentType(MediaType.TEXT_XML)
            .body(request)
            .retrieve()
            .body(String.class);
    if (response == null || response.isBlank()) {
      throw new IllegalStateException("AquaCo returned an empty SOAP response");
    }
    return response;
  }

  private static String soapRequest(
      BillerIntegrationProperties.AquaCo config, String operation, String innerXml) {
    return "<soapenv:Envelope "
        + "xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
        + "xmlns:aq=\""
        + config.getNamespace()
        + "\">"
        + "<soapenv:Header/><soapenv:Body>"
        + "<aq:"
        + operation
        + ">"
        + innerXml
        + "</aq:"
        + operation
        + ">"
        + "</soapenv:Body></soapenv:Envelope>";
  }

  private static String element(
      BillerIntegrationProperties.AquaCo config, String logicalName, String value) {
    String name = config.getRequestElements().get(logicalName);
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Missing AquaCo request element: " + logicalName);
    }
    return "<aq:" + name + ">" + escapeXml(value) + "</aq:" + name + ">";
  }

  private static String escapeXml(String value) {
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static Document parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      return factory
          .newDocumentBuilder()
          .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalArgumentException("Malformed AquaCo SOAP response", ex);
    }
  }

  private static boolean hasFault(Document document) {
    NodeList faults = document.getElementsByTagNameNS("*", "Fault");
    return faults.getLength() > 0;
  }

  private static String value(
      Document document, BillerIntegrationProperties.AquaCo config, String logicalName) {
    String name = config.getResponseElements().get(logicalName);
    if (name == null || name.isBlank()) {
      return null;
    }
    NodeList nodes = document.getElementsByTagNameNS("*", name);
    for (int i = 0; i < nodes.getLength(); i++) {
      String text = nodes.item(i).getTextContent().trim();
      if (!text.isEmpty()) {
        return text;
      }
    }
    return null;
  }

  private static List<String> codes(String csv) {
    return java.util.Arrays.stream(csv.split(","))
        .map(String::trim)
        .map(s -> s.toUpperCase(Locale.ROOT))
        .filter(s -> !s.isEmpty())
        .toList();
  }

  private static String upper(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  private static BillerInquiryResult notFoundResult(
      BillerInquiryCommand command, String errorCode, String errorMessage) {
    return new BillerInquiryResult(
        command.billerCode(),
        command.serviceCode(),
        command.accountIdentifier(),
        null,
        null,
        false,
        errorCode,
        errorMessage);
  }
}
