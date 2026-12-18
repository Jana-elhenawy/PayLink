package com.paylink.biller.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration for catalog routing, provider protocols and local mock billers.
 *
 * <p>No secret value is stored here. Credential fields are environment-variable names resolved by
 * the owning adapter at request time.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.billers")
public class BillerIntegrationProperties {

  @NotNull private Duration defaultTimeout = Duration.ofSeconds(10);
  private Map<String, Provider> providers = new HashMap<>();
  @Valid private ElectroCo electroco = new ElectroCo();
  @Valid private AquaCo aquaco = new AquaCo();
  @Valid private TopUpNet topupnet = new TopUpNet();
  @Valid private Mock mock = new Mock();

  public Duration getDefaultTimeout() {
    return defaultTimeout;
  }

  public void setDefaultTimeout(Duration defaultTimeout) {
    this.defaultTimeout = defaultTimeout;
  }

  public Map<String, Provider> getProviders() {
    return providers;
  }

  public void setProviders(Map<String, Provider> providers) {
    this.providers = providers;
  }

  public ElectroCo getElectroco() {
    return electroco;
  }

  public void setElectroco(ElectroCo electroco) {
    this.electroco = electroco;
  }

  public AquaCo getAquaco() {
    return aquaco;
  }

  public void setAquaco(AquaCo aquaco) {
    this.aquaco = aquaco;
  }

  public TopUpNet getTopupnet() {
    return topupnet;
  }

  public void setTopupnet(TopUpNet topupnet) {
    this.topupnet = topupnet;
  }

  public Mock getMock() {
    return mock;
  }

  public void setMock(Mock mock) {
    this.mock = mock;
  }

  public Provider provider(String providerCode) {
    String key = providerCode == null ? "" : providerCode.trim().toUpperCase(java.util.Locale.ROOT);
    Provider provider = providers.get(key);
    if (provider == null) {
      throw new IllegalArgumentException("No configuration for provider " + providerCode);
    }
    return provider;
  }

  public static class Provider {
    private String baseUrl;
    private String apiVersion = "v1";
    private Duration timeout;
    private String credentialReference;

    public String getBaseUrl() {
      return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
      this.baseUrl = baseUrl;
    }

    public String getApiVersion() {
      return apiVersion;
    }

    public void setApiVersion(String apiVersion) {
      this.apiVersion = apiVersion;
    }

    public Duration getTimeout() {
      return timeout;
    }

    public void setTimeout(Duration timeout) {
      this.timeout = timeout;
    }

    public String getCredentialReference() {
      return credentialReference;
    }

    public void setCredentialReference(String credentialReference) {
      this.credentialReference = credentialReference;
    }
  }

  /**
   * ElectroCo v2 settings. Field names are configurable because the repository does not contain the
   * provider's exact renamed-field specification. Values shown in application-billers.yml belong to
   * the local mock contract only.
   */
  public static class ElectroCo {
    private String inquiryPath = "/mock/electroco/inquiry";
    private String paymentPath = "/mock/electroco/payment";
    private String signatureHeader = "X-Signature";
    private String signingSecret = "";
    private String amountUnit = "PIASTERS";
    private Map<String, String> requestFields = new HashMap<>();
    private Map<String, String> responseFields = new HashMap<>();
    private List<String> confirmedValues = new ArrayList<>(List.of("CONFIRMED", "SUCCESS"));
    private List<String> refusedValues = new ArrayList<>(List.of("REFUSED", "DECLINED"));
    private List<String> notFoundValues = new ArrayList<>(List.of("BILL_NOT_FOUND", "NOT_FOUND"));

    public String getInquiryPath() {
      return inquiryPath;
    }

    public void setInquiryPath(String inquiryPath) {
      this.inquiryPath = inquiryPath;
    }

    public String getPaymentPath() {
      return paymentPath;
    }

    public void setPaymentPath(String paymentPath) {
      this.paymentPath = paymentPath;
    }

    public String getSignatureHeader() {
      return signatureHeader;
    }

    public void setSignatureHeader(String signatureHeader) {
      this.signatureHeader = signatureHeader;
    }

    public String getSigningSecret() {
      return signingSecret;
    }

    public void setSigningSecret(String signingSecret) {
      this.signingSecret = signingSecret;
    }

    public String getAmountUnit() {
      return amountUnit;
    }

    public void setAmountUnit(String amountUnit) {
      this.amountUnit = amountUnit;
    }

    public Map<String, String> getRequestFields() {
      return requestFields;
    }

    public void setRequestFields(Map<String, String> requestFields) {
      this.requestFields = requestFields;
    }

    public Map<String, String> getResponseFields() {
      return responseFields;
    }

    public void setResponseFields(Map<String, String> responseFields) {
      this.responseFields = responseFields;
    }

    public List<String> getConfirmedValues() {
      return confirmedValues;
    }

    public void setConfirmedValues(List<String> confirmedValues) {
      this.confirmedValues = confirmedValues;
    }

    public List<String> getRefusedValues() {
      return refusedValues;
    }

    public void setRefusedValues(List<String> refusedValues) {
      this.refusedValues = refusedValues;
    }

    public List<String> getNotFoundValues() {
      return notFoundValues;
    }

    public void setNotFoundValues(List<String> notFoundValues) {
      this.notFoundValues = notFoundValues;
    }
  }

  /**
   * SOAP/XML settings. Element names remain configurable until the Brief's contract is supplied.
   */
  public static class AquaCo {
    private String soapPath = "/mock/aquaco/soap";
    private String namespace = "http://paylink.local/mock/aquaco";
    private String inquiryOperation = "InquireBill";
    private String paymentOperation = "PayBill";
    private String statusOperation = "QueryPayment";
    private String refusedCodes = "REFUSED,INVALID_ACCOUNT,AMOUNT_ABOVE_BILL";
    private String successCodes = "CONFIRMED,SUCCESS";
    private String notFoundCodes = "BILL_NOT_FOUND,NOT_FOUND";
    private Map<String, String> requestElements = new HashMap<>();
    private Map<String, String> responseElements = new HashMap<>();

    public String getSoapPath() {
      return soapPath;
    }

    public void setSoapPath(String soapPath) {
      this.soapPath = soapPath;
    }

    public String getNamespace() {
      return namespace;
    }

    public void setNamespace(String namespace) {
      this.namespace = namespace;
    }

    public String getInquiryOperation() {
      return inquiryOperation;
    }

    public void setInquiryOperation(String inquiryOperation) {
      this.inquiryOperation = inquiryOperation;
    }

    public String getPaymentOperation() {
      return paymentOperation;
    }

    public void setPaymentOperation(String paymentOperation) {
      this.paymentOperation = paymentOperation;
    }

    public String getStatusOperation() {
      return statusOperation;
    }

    public void setStatusOperation(String statusOperation) {
      this.statusOperation = statusOperation;
    }

    public String getRefusedCodes() {
      return refusedCodes;
    }

    public void setRefusedCodes(String refusedCodes) {
      this.refusedCodes = refusedCodes;
    }

    public String getSuccessCodes() {
      return successCodes;
    }

    public void setSuccessCodes(String successCodes) {
      this.successCodes = successCodes;
    }

    public String getNotFoundCodes() {
      return notFoundCodes;
    }

    public void setNotFoundCodes(String notFoundCodes) {
      this.notFoundCodes = notFoundCodes;
    }

    public Map<String, String> getRequestElements() {
      return requestElements;
    }

    public void setRequestElements(Map<String, String> requestElements) {
      this.requestElements = requestElements;
    }

    public Map<String, String> getResponseElements() {
      return responseElements;
    }

    public void setResponseElements(Map<String, String> responseElements) {
      this.responseElements = responseElements;
    }
  }

  /**
   * TopUpNet settings. Callback field names are implementation choices pending provider material.
   */
  public static class TopUpNet {
    private String paymentPath = "/mock/topupnet/payment";
    private String statusPath = "/mock/topupnet/status";
    private String signatureHeader = "X-TopUpNet-Signature";
    private String callbackSecretReference = "TOPUPNET_CALLBACK_SECRET";
    private String callbackSecret = "";
    private String paymentReferenceField = "paymentReference";
    private String statusField = "status";
    private String eventIdField = "eventId";
    private List<String> acceptedValues = new ArrayList<>(List.of("ACCEPTED", "PENDING"));
    private List<String> successValues = new ArrayList<>(List.of("SUCCESS", "CONFIRMED"));
    private List<String> failedValues = new ArrayList<>(List.of("FAILED", "FAILED_BY_BILLER"));

    public String getPaymentPath() {
      return paymentPath;
    }

    public void setPaymentPath(String paymentPath) {
      this.paymentPath = paymentPath;
    }

    public String getStatusPath() {
      return statusPath;
    }

    public void setStatusPath(String statusPath) {
      this.statusPath = statusPath;
    }

    public String getSignatureHeader() {
      return signatureHeader;
    }

    public void setSignatureHeader(String signatureHeader) {
      this.signatureHeader = signatureHeader;
    }

    public String getCallbackSecretReference() {
      return callbackSecretReference;
    }

    public void setCallbackSecretReference(String callbackSecretReference) {
      this.callbackSecretReference = callbackSecretReference;
    }

    public String getCallbackSecret() {
      return callbackSecret;
    }

    public void setCallbackSecret(String callbackSecret) {
      this.callbackSecret = callbackSecret;
    }

    public String getPaymentReferenceField() {
      return paymentReferenceField;
    }

    public void setPaymentReferenceField(String paymentReferenceField) {
      this.paymentReferenceField = paymentReferenceField;
    }

    public String getStatusField() {
      return statusField;
    }

    public void setStatusField(String statusField) {
      this.statusField = statusField;
    }

    public String getEventIdField() {
      return eventIdField;
    }

    public void setEventIdField(String eventIdField) {
      this.eventIdField = eventIdField;
    }

    public List<String> getAcceptedValues() {
      return acceptedValues;
    }

    public void setAcceptedValues(List<String> acceptedValues) {
      this.acceptedValues = acceptedValues;
    }

    public List<String> getSuccessValues() {
      return successValues;
    }

    public void setSuccessValues(List<String> successValues) {
      this.successValues = successValues;
    }

    public List<String> getFailedValues() {
      return failedValues;
    }

    public void setFailedValues(List<String> failedValues) {
      this.failedValues = failedValues;
    }
  }

  /** Settings for the profile-gated local mock billers. */
  public static class Mock {
    private String scenario = "SUCCESS";
    @PositiveOrZero private long delayMillis = 0;

    public String getScenario() {
      return scenario;
    }

    public void setScenario(String scenario) {
      this.scenario = scenario;
    }

    public long getDelayMillis() {
      return delayMillis;
    }

    public void setDelayMillis(long delayMillis) {
      this.delayMillis = delayMillis;
    }
  }
}
