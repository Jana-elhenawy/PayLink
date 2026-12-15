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
import org.springframework.stereotype.Service;

/**
 * Implements Mazen's {@link BillerPort} using catalog routing and provider adapters.
 *
 * <p>This class contains no provider-specific protocol code and never touches wallet or payment
 * state. Communication errors are always mapped to UNKNOWN, never to a definitive refusal.
 */
@Service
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
    BillerRouting routing;
    BillerAdapter adapter;
    try {
      routing = catalogService.routingFor(command.billerCode(), command.serviceCode());
      adapter = adapterFactory.adapterFor(routing);
    } catch (RuntimeException ex) {
      log.warn("Biller inquiry rejected before provider call: {}", ex.getMessage());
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
    BillerRouting routing;
    BillerAdapter adapter;
    try {
      routing = catalogService.routingFor(command.billerCode(), command.serviceCode());
      adapter = adapterFactory.adapterFor(routing);
    } catch (RuntimeException ex) {
      log.warn("Payment rejected before provider call: {}", ex.getMessage());
      if (ex instanceof BillerCatalogException catalogException
          && "BILLER_DISABLED".equals(catalogException.getCode())) {
        return new BillerPaymentResult(
            BillerOutcome.REFUSED, null, "BILLER_DISABLED", "Biller service is disabled.");
      }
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

  /** Status re-query hook for Mazen's Unknown-payment orchestration. */
  public BillerStatusResult queryStatus(BillerStatusCommand command) {
    try {
      BillerRouting routing =
          catalogService.routingFor(command.billerCode(), command.serviceCode());
      return adapterFactory.adapterFor(routing).queryStatus(command, routing);
    } catch (RuntimeException ex) {
      log.warn("Biller status query failed for {}", command.paymentReference(), ex);
      return BillerStatusResult.unknown("Biller status could not be determined.");
    }
  }

  /** Returns the amount cached by a prior inquiry, used by adapters that reject overpayment. */
  public java.util.Optional<BigDecimal> inquiredAmount(
      String billerCode, String serviceCode, String accountIdentifier) {
    return inquiryAmountCache.find(billerCode, serviceCode, accountIdentifier);
  }
}
