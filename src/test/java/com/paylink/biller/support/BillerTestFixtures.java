package com.paylink.biller.support;

import com.paylink.biller.catalog.entity.BillerEntity;
import com.paylink.biller.catalog.entity.BillerServiceEntity;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shared configuration and entity builders for biller module tests. */
public final class BillerTestFixtures {

  public static final String SIGNING_SECRET = "test-signing-secret";
  public static final String CALLBACK_SECRET = "test-callback-secret";

  private BillerTestFixtures() {}

  public static BillerIntegrationProperties properties() {
    BillerIntegrationProperties properties = new BillerIntegrationProperties();
    properties.setDefaultTimeout(Duration.ofSeconds(10));
    properties
        .getProviders()
        .put("ELECTROCO", provider("http://localhost", "v2", "ELECTROCO_SIGNING_SECRET"));
    properties.getProviders().put("AQUACO", provider("http://localhost", "soap11", null));
    properties.getProviders().put("TOPUPNET", provider("http://localhost", "v1", null));

    BillerIntegrationProperties.ElectroCo electroco = properties.getElectroco();
    electroco.setSigningSecret(SIGNING_SECRET);
    electroco.setRequestFields(
        Map.of(
            "reference", "paymentReference", "account", "meterNumber", "amount", "amountPiasters"));
    electroco.setResponseFields(
        Map.of(
            "status",
            "status",
            "reference",
            "transactionReference",
            "bill-amount",
            "amountPiasters",
            "error-code",
            "errorCode",
            "error-message",
            "errorMessage"));
    electroco.setConfirmedValues(List.of("CONFIRMED", "SUCCESS"));
    electroco.setRefusedValues(List.of("REFUSED", "DECLINED"));
    electroco.setNotFoundValues(List.of("BILL_NOT_FOUND"));

    BillerIntegrationProperties.AquaCo aquaco = properties.getAquaco();
    aquaco.setRequestElements(
        Map.of(
            "reference",
            "PaymentReference",
            "account",
            "AccountIdentifier",
            "amount",
            "AmountEgp"));
    aquaco.setResponseElements(
        Map.of(
            "status",
            "Status",
            "reference",
            "TransactionReference",
            "amount",
            "AmountEgp",
            "error-code",
            "ErrorCode",
            "error-message",
            "ErrorMessage"));
    aquaco.setSuccessCodes("CONFIRMED,SUCCESS");
    aquaco.setRefusedCodes("REFUSED,INVALID_ACCOUNT,AMOUNT_ABOVE_BILL");
    aquaco.setNotFoundCodes("BILL_NOT_FOUND");

    BillerIntegrationProperties.TopUpNet topupnet = properties.getTopupnet();
    topupnet.setCallbackSecret(CALLBACK_SECRET);
    return properties;
  }

  public static BillerIntegrationProperties.Provider provider(
      String baseUrl, String apiVersion, String credentialReference) {
    BillerIntegrationProperties.Provider provider = new BillerIntegrationProperties.Provider();
    provider.setBaseUrl(baseUrl);
    provider.setApiVersion(apiVersion);
    provider.setTimeout(Duration.ofSeconds(10));
    provider.setCredentialReference(credentialReference);
    return provider;
  }

  public static BillerRouting routing(
      String providerCode, String baseUrl, String apiVersion, Duration timeout) {
    return new BillerRouting(providerCode, baseUrl, apiVersion, timeout, providerCode + "_SECRET");
  }

  public static BillerEntity biller(String code, String providerCode, boolean active) {
    BillerEntity biller = new BillerEntity();
    biller.setBillerId(UUID.randomUUID());
    biller.setBillerCode(code);
    biller.setBillerName(code + " Name");
    biller.setBillerType("UTILITY");
    biller.setProviderCode(providerCode);
    biller.setActive(active);
    biller.setCreatedAt(Instant.now());
    biller.setUpdatedAt(Instant.now());
    return biller;
  }

  public static BillerServiceEntity service(
      BillerEntity biller, String code, String min, String max, boolean active) {
    BillerServiceEntity service = new BillerServiceEntity();
    service.setServiceId(UUID.randomUUID());
    service.setBiller(biller);
    service.setServiceCode(code);
    service.setServiceName(code + " Service");
    service.setServiceCategory("UTILITY");
    service.setRequiredFields("account");
    service.setMinAmount(new BigDecimal(min));
    service.setMaxAmount(new BigDecimal(max));
    service.setActive(active);
    service.setInquirySupported(true);
    service.setCreatedAt(Instant.now());
    service.setUpdatedAt(Instant.now());
    return service;
  }
}
