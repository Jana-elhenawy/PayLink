package com.paylink.biller.integration;

import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.contract.BillerStatusResult;
import com.paylink.biller.contract.InquiryAmountCache;
import com.paylink.biller.exception.BillerCatalogException;
import com.paylink.biller.factory.BillerAdapterFactory;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerStatusQuery;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Implements Mazen's {@link BillerPort} using catalog routing and provider adapters.
 *
 * <p>This class contains no provider-specific protocol code and never touches wallet or payment
 * state. Communication errors are always mapped to UNKNOWN, never to a definitive refusal.
 */
@Service
@Profile("billers")
public class BillerIntegrationService implements BillerPort {

  private static final Logger log = LoggerFactory.getLogger(BillerIntegrationService.class);

  private final BillerCatalogService catalogService;
  private final BillerAdapterFactory adapterFactory;
  private final InquiryAmountCache inquiryAmountCache;

  public BillerIntegrationService(
      BillerCatalogService catalogService,
      BillerAdapterFactory adapterFactory,
      InquiryAmountCache inquiryAmountCache) {
    this.catalogService = catalogService;
    this.adapterFactory = adapterFactory;
    this.inquiryAmountCache = inquiryAmountCache;
  }

  @Override
  public BillerInquiryResult inquire(BillerInquiryCommand command) {
    if (command == null) {
      return new BillerInquiryResult(
          null,
          null,
          null,
          null,
          null,
          false,
          "INVALID_INPUT",
          "Inquiry command must not be null.");
    }
    BillerRouting routing;
    BillerAdapter adapter;
    try {
      routing = catalogService.routingFor(command.billerCode(), command.serviceCode());
      adapter = adapterFactory.adapterFor(routing);
    } catch (BillerCatalogException ex) {
      log.warn(
          "Biller inquiry preflight rejected (billerCode={}, serviceCode={}): {}",
          command.billerCode(),
          command.serviceCode(),
          ex.getMessage(),
          ex);
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          ex.getCode(),
          ex.getMessage());
    } catch (RuntimeException ex) {
      log.warn(
          "Biller inquiry preflight failed before provider call (billerCode={}, serviceCode={}): {}",
          command.billerCode(),
          command.serviceCode(),
          ex.getMessage(),
          ex);
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          "BILLER_UNAVAILABLE",
          "Biller is unavailable for this service.");
    }

    BillerInquiryResult result;
    try {
      result = adapter.inquire(command, routing);
    } catch (RuntimeException ex) {
      log.warn("Biller inquiry failed for provider {}", routing.providerCode(), ex);
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          "BILLER_UNAVAILABLE",
          "Biller did not provide a definitive answer.");
    }

    if (result == null) {
      return new BillerInquiryResult(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          null,
          null,
          false,
          "BILLER_UNAVAILABLE",
          "Biller returned an empty response.");
    }
    if (result.billFound() && result.billAmount() != null) {
      inquiryAmountCache.put(
          command.billerCode(),
          command.serviceCode(),
          command.accountIdentifier(),
          result.billAmount());
    }
    return result;
  }

  @Override
  public BillerPaymentResult submitPayment(BillerPaymentCommand command) {
    if (command == null) {
      return new BillerPaymentResult(
          BillerOutcome.REFUSED, null, "INVALID_INPUT", "Payment command must not be null.");
    }
    BillerRouting routing;
    BillerAdapter adapter;
    try {
      routing = catalogService.routingFor(command.billerCode(), command.serviceCode());
      adapter = adapterFactory.adapterFor(routing);
    } catch (BillerCatalogException ex) {
      log.warn(
          "Biller payment preflight rejected (billerCode={}, serviceCode={}): {}",
          command.billerCode(),
          command.serviceCode(),
          ex.getMessage(),
          ex);
      // Pre-flight catalog/validation errors (including BILLER_DISABLED, unknown biller/service,
      // unsupported service) are definitive non-provider rejections. They must not be mapped to
      // provider UNKNOWN outcomes or retried as ambiguous provider failures.
      return new BillerPaymentResult(BillerOutcome.REFUSED, null, ex.getCode(), ex.getMessage());
    } catch (RuntimeException ex) {
      log.warn(
          "Biller payment preflight failed before provider call (billerCode={}, serviceCode={}): {}",
          command.billerCode(),
          command.serviceCode(),
          ex.getMessage(),
          ex);
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, "BILLER_UNAVAILABLE", "Biller service is unavailable.");
    }

    try {
      BillerPaymentResult result = adapter.submitPayment(command, routing);
      if (result == null || result.status() == null) {
        return new BillerPaymentResult(
            BillerOutcome.UNKNOWN, null, null, "Biller returned an empty response.");
      }
      return result;
    } catch (RuntimeException ex) {
      log.warn(
          "Biller submission failed without definitive refusal for {}",
          command.paymentReference(),
          ex);
      return new BillerPaymentResult(
          BillerOutcome.UNKNOWN, null, null, "Biller communication timed out or failed.");
    }
  }

  /** Status re-query hook for Mazen's Unknown-payment orchestration. */
  public BillerStatusResult queryStatus(BillerStatusCommand command) {
    if (command == null) {
      return BillerStatusResult.unknown("Status query command must not be null.");
    }
    try {
      BillerRouting routing =
          catalogService.routingFor(command.billerCode(), command.serviceCode());
      return adapterFactory.adapterFor(routing).queryStatus(command, routing);
    } catch (BillerCatalogException ex) {
      // Existing UNKNOWN payments may need resolution after a biller/service is disabled.
      // Do not permit new inquiry/payment, but allow status re-query when trusted routing exists.
      if (!"BILLER_DISABLED".equals(ex.getCode())) {
        log.warn("Biller status query rejected before provider call: {}", ex.getMessage());
        return BillerStatusResult.unknown(ex.getMessage());
      }
      try {
        BillerRouting routing =
            catalogService.routingForStatusQuery(command.billerCode(), command.serviceCode());
        return adapterFactory.adapterFor(routing).queryStatus(command, routing);
      } catch (RuntimeException routingEx) {
        log.warn("Biller status query failed for {}", command.paymentReference(), routingEx);
        return BillerStatusResult.unknown("Biller status could not be determined.");
      }
    } catch (RuntimeException ex) {
      log.warn("Biller status query failed for {}", command.paymentReference(), ex);
      return BillerStatusResult.unknown("Biller status could not be determined.");
    }
  }

  /**
   * Bridges Mazen's 5-field payment status contract to the internal biller status re-query hook.
   */
  @Override
  public com.paylink.payment.port.BillerStatusResult checkPaymentStatus(BillerStatusQuery query) {
    if (query == null) {
      return com.paylink.payment.port.BillerStatusResult.unknown(
          "Biller status query must not be null.");
    }
    BillerStatusResult result =
        queryStatus(
            new BillerStatusCommand(
                query.paymentReference(),
                query.billerCode(),
                query.serviceCode(),
                query.accountIdentifier(),
                query.billerTransactionReference()));
    if (result == null) {
      return com.paylink.payment.port.BillerStatusResult.unknown(
          "Biller returned an empty status response.");
    }
    return new com.paylink.payment.port.BillerStatusResult(
        result.outcome(),
        result.billerTransactionReference(),
        result.errorCode(),
        result.errorMessage(),
        result.observedAt());
  }

  /** Returns the amount cached by a prior inquiry, used by adapters that reject overpayment. */
  public java.util.Optional<BigDecimal> inquiredAmount(
      String billerCode, String serviceCode, String accountIdentifier) {
    return inquiryAmountCache.find(billerCode, serviceCode, accountIdentifier);
  }
}
