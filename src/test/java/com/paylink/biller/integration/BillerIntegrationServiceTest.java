package com.paylink.biller.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.contract.BillerStatusCommand;
import com.paylink.biller.contract.BillerStatusResult;
import com.paylink.biller.contract.InquiryAmountCache;
import com.paylink.biller.exception.BillerCatalogException;
import com.paylink.biller.exception.BillerIntegrationException;
import com.paylink.biller.factory.BillerAdapterFactory;
import com.paylink.biller.support.BillerTestFixtures;
import com.paylink.payment.port.BillerPort.BillerInquiryCommand;
import com.paylink.payment.port.BillerPort.BillerInquiryResult;
import com.paylink.payment.port.BillerPort.BillerOutcome;
import com.paylink.payment.port.BillerPort.BillerPaymentCommand;
import com.paylink.payment.port.BillerPort.BillerPaymentResult;
import com.paylink.payment.port.BillerStatusQuery;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BillerIntegrationServiceTest {

  private static final Instant OBSERVED_AT = Instant.parse("2026-12-17T10:15:30Z");

  @Mock private BillerCatalogService catalogService;
  @Mock private BillerAdapterFactory adapterFactory;
  @Mock private InquiryAmountCache inquiryAmountCache;
  @Mock private BillerAdapter adapter;

  private BillerIntegrationService service;
  private BillerRouting routing;

  @BeforeEach
  void setUp() {
    service = new BillerIntegrationService(catalogService, adapterFactory, inquiryAmountCache);
    routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v2", Duration.ofSeconds(10));
  }

  private BillerInquiryCommand inquiry() {
    return new BillerInquiryCommand("ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("100"));
  }

  private BillerPaymentCommand payment() {
    return new BillerPaymentCommand(
        "PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("100"));
  }

  private BillerStatusQuery statusQuery() {
    return new BillerStatusQuery("PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", "REF-1");
  }

  private BillerStatusResult statusResult(
      BillerOutcome outcome, String errorCode, String errorMessage) {
    return new BillerStatusResult(outcome, "BILLER-REF-2", errorCode, errorMessage, OBSERVED_AT);
  }

  private void assertStatusMapped(
      com.paylink.payment.port.BillerStatusResult result,
      BillerOutcome outcome,
      String errorCode,
      String errorMessage) {
    assertEquals(outcome, result.outcome());
    assertEquals("BILLER-REF-2", result.billerTransactionReference());
    assertEquals(errorCode, result.errorCode());
    assertEquals(errorMessage, result.errorMessage());
    assertEquals(OBSERVED_AT, result.observedAt());
  }

  @Test
  void inquireRoutesThroughAdapterAndCachesBillAmount() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.inquire(any(BillerInquiryCommand.class), eq(routing)))
        .thenReturn(
            new BillerInquiryResult(
                "ELECTRO",
                "ELECTRICITY",
                "METER-1",
                new BigDecimal("350.00"),
                "REF-1",
                true,
                null,
                null));

    var result = service.inquire(inquiry());

    assertTrue(result.billFound());
    assertEquals(new BigDecimal("350.00"), result.billAmount());
    verify(inquiryAmountCache).put("ELECTRO", "ELECTRICITY", "METER-1", new BigDecimal("350.00"));
  }

  @Test
  void inconclusiveInquiryIsNotDefinitive() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.inquire(any(BillerInquiryCommand.class), eq(routing)))
        .thenThrow(new IllegalStateException("socket timeout"));

    var result = service.inquire(inquiry());

    assertFalse(result.billFound());
    assertNull(result.billAmount());
    assertEquals("BILLER_UNAVAILABLE", result.errorCode());
  }

  @Test
  void submitPaymentPassesThroughDefinitiveOutcome() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.submitPayment(any(BillerPaymentCommand.class), eq(routing)))
        .thenReturn(new BillerPaymentResult(BillerOutcome.CONFIRMED, "REF-1", null, null));

    assertEquals(BillerOutcome.CONFIRMED, service.submitPayment(payment()).status());
  }

  @Test
  void submitPaymentTransportFailureBecomesUnknownNotRefused() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.submitPayment(any(BillerPaymentCommand.class), eq(routing)))
        .thenThrow(new IllegalStateException("read timed out"));

    var result = service.submitPayment(payment());

    assertEquals(BillerOutcome.UNKNOWN, result.status());
    assertNull(result.errorCode());
  }

  @Test
  void submitPaymentEmptyResultBecomesUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.submitPayment(any(BillerPaymentCommand.class), eq(routing))).thenReturn(null);

    assertEquals(BillerOutcome.UNKNOWN, service.submitPayment(payment()).status());
  }

  @Test
  void disabledBillerIsPreFlightDefinitiveRefusal() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY"))
        .thenThrow(BillerCatalogException.disabled("ELECTRO"));

    var result = service.submitPayment(payment());

    assertEquals(BillerOutcome.REFUSED, result.status());
    assertEquals("BILLER_DISABLED", result.errorCode());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void unknownBillerCodeIsCatalogValidationErrorNotUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY"))
        .thenThrow(BillerCatalogException.notFound("ELECTRO"));

    var inquiryResult = service.inquire(inquiry());
    assertFalse(inquiryResult.billFound());
    assertEquals("BILLER_NOT_FOUND", inquiryResult.errorCode());

    var paymentResult = service.submitPayment(payment());
    assertEquals(BillerOutcome.REFUSED, paymentResult.status());
    assertEquals("BILLER_NOT_FOUND", paymentResult.errorCode());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void unsupportedServiceIsCatalogValidationErrorNotUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY"))
        .thenThrow(BillerCatalogException.unsupportedService("ELECTRO", "ELECTRICITY"));

    var inquiryResult = service.inquire(inquiry());
    assertFalse(inquiryResult.billFound());
    assertEquals("UNSUPPORTED_SERVICE", inquiryResult.errorCode());

    var paymentResult = service.submitPayment(payment());
    assertEquals(BillerOutcome.REFUSED, paymentResult.status());
    assertEquals("UNSUPPORTED_SERVICE", paymentResult.errorCode());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void missingAdapterIsUnknownNotRefused() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing))
        .thenThrow(BillerIntegrationException.noAdapter("ELECTROCO"));

    var result = service.submitPayment(payment());

    assertEquals(BillerOutcome.UNKNOWN, result.status());
    assertEquals("BILLER_UNAVAILABLE", result.errorCode());
  }

  @Test
  void disabledBillerInquiryPreservesCatalogError() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY"))
        .thenThrow(BillerCatalogException.disabled("ELECTRO"));

    var result = service.inquire(inquiry());

    assertFalse(result.billFound());
    assertEquals("BILLER_DISABLED", result.errorCode());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void statusQueryFailureIsUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenThrow(new IllegalStateException("provider down"));

    var result =
        service.queryStatus(
            new BillerStatusCommand("PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", "REF-1"));

    assertEquals(BillerOutcome.UNKNOWN, result.outcome());
  }

  @Test
  void statusQueryUsesStatusRoutingWhenBillerIsDisabled() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY"))
        .thenThrow(BillerCatalogException.disabled("ELECTRO"));
    when(catalogService.routingForStatusQuery("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenReturn(
            new com.paylink.biller.contract.BillerStatusResult(
                BillerOutcome.CONFIRMED, "REF-1", null, null, java.time.Instant.now()));

    var result =
        service.queryStatus(
            new BillerStatusCommand("PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", "REF-1"));

    assertEquals(BillerOutcome.CONFIRMED, result.outcome());
    verify(catalogService).routingForStatusQuery("ELECTRO", "ELECTRICITY");
  }

  @Test
  void nullCommandsFailSafelyWithoutCallingCatalogOrAdapters() {
    var inquiryResult = service.inquire(null);
    assertFalse(inquiryResult.billFound());
    assertEquals("INVALID_INPUT", inquiryResult.errorCode());

    var paymentResult = service.submitPayment(null);
    assertEquals(BillerOutcome.REFUSED, paymentResult.status());
    assertEquals("INVALID_INPUT", paymentResult.errorCode());

    var statusResult = service.queryStatus(null);
    assertEquals(BillerOutcome.UNKNOWN, statusResult.outcome());
    verify(catalogService, never()).routingFor(any(), any());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void checkPaymentStatusMapsConfirmedOutcomeAndAllFiveQueryFields() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenReturn(statusResult(BillerOutcome.CONFIRMED, null, null));

    var result = service.checkPaymentStatus(statusQuery());

    assertStatusMapped(result, BillerOutcome.CONFIRMED, null, null);
    verify(adapter)
        .queryStatus(
            new BillerStatusCommand("PAY-1", "ELECTRO", "ELECTRICITY", "METER-1", "REF-1"),
            routing);
  }

  @Test
  void checkPaymentStatusMapsAcceptedOutcome() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenReturn(statusResult(BillerOutcome.ACCEPTED, null, null));

    var result = service.checkPaymentStatus(statusQuery());

    assertStatusMapped(result, BillerOutcome.ACCEPTED, null, null);
  }

  @Test
  void checkPaymentStatusMapsRefusedOutcomeWithDiagnostics() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenReturn(
            statusResult(BillerOutcome.REFUSED, "BILLER_REFUSED", "biller rejected payment"));

    var result = service.checkPaymentStatus(statusQuery());

    assertStatusMapped(result, BillerOutcome.REFUSED, "BILLER_REFUSED", "biller rejected payment");
  }

  @Test
  void checkPaymentStatusMapsUnknownOutcome() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenReturn(
            statusResult(BillerOutcome.UNKNOWN, "BILLER_UNAVAILABLE", "status unresolved"));

    var result = service.checkPaymentStatus(statusQuery());

    assertStatusMapped(result, BillerOutcome.UNKNOWN, "BILLER_UNAVAILABLE", "status unresolved");
  }

  @Test
  void checkPaymentStatusNullQueryIsUnknownWithoutProviderCalls() {
    var result = service.checkPaymentStatus(null);

    assertEquals(BillerOutcome.UNKNOWN, result.outcome());
    assertNull(result.billerTransactionReference());
    assertNull(result.errorCode());
    assertTrue(result.errorMessage().contains("must not be null"));
    verify(catalogService, never()).routingFor(any(), any());
    verify(adapterFactory, never()).adapterFor(any());
  }

  @Test
  void checkPaymentStatusNullProviderResultIsUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing))).thenReturn(null);

    var result = service.checkPaymentStatus(statusQuery());

    assertEquals(BillerOutcome.UNKNOWN, result.outcome());
    assertNull(result.billerTransactionReference());
    assertNull(result.errorCode());
    assertTrue(result.errorMessage().contains("empty status response"));
  }

  @Test
  void checkPaymentStatusProviderExceptionIsUnknown() {
    when(catalogService.routingFor("ELECTRO", "ELECTRICITY")).thenReturn(routing);
    when(adapterFactory.adapterFor(routing)).thenReturn(adapter);
    when(adapter.queryStatus(any(BillerStatusCommand.class), eq(routing)))
        .thenThrow(new IllegalStateException("provider down"));

    var result = service.checkPaymentStatus(statusQuery());

    assertEquals(BillerOutcome.UNKNOWN, result.outcome());
    assertNull(result.billerTransactionReference());
    // The internal status hook's UNKNOWN result is preserved, including its error code.
    assertEquals("BILLER_UNAVAILABLE", result.errorCode());
    assertTrue(result.errorMessage().contains("could not be determined"));
  }
}
