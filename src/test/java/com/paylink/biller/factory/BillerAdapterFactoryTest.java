package com.paylink.biller.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.exception.BillerIntegrationException;
import com.paylink.biller.support.BillerTestFixtures;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerAdapterFactoryTest {

  private static BillerAdapter adapter(String providerCode, boolean supports) {
    return adapter(providerCode, null, supports);
  }

  private static BillerAdapter adapter(
      String providerCode, String apiVersion, boolean supports) {
    BillerAdapter adapter = mock(BillerAdapter.class);
    when(adapter.providerCode()).thenReturn(providerCode);
    when(adapter.apiVersion()).thenReturn(apiVersion);
    if (apiVersion == null) {
      when(adapter.supports(org.mockito.ArgumentMatchers.any())).thenReturn(supports);
    } else {
      when(adapter.supports(org.mockito.ArgumentMatchers.any()))
          .thenAnswer(
              invocation -> {
                BillerRouting routing = invocation.getArgument(0);
                return supports
                    && providerCode.equalsIgnoreCase(routing.providerCode())
                    && apiVersion.equalsIgnoreCase(routing.apiVersion());
              });
    }
    return adapter;
  }

  @Test
  void selectsAdapterCaseInsensitively() {
    BillerAdapter electroco = adapter("ElectroCo", true);
    BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electroco));
    BillerRouting routing =
        BillerTestFixtures.routing("electroco", "http://localhost", "v2", Duration.ofSeconds(10));

    assertEquals(electroco, factory.adapterFor(routing));
    assertTrue(factory.supportedProviders().contains("ELECTROCO"));
  }

  @Test
  void selectsVersionSpecificAdapterWhenMultipleVersionsAreRegistered() {
    BillerAdapter electroV1 = adapter("ELECTROCO", "v1", true);
    BillerAdapter electroV2 = adapter("ELECTROCO", "v2", true);
    BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electroV1, electroV2));

    BillerRouting v1Routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v1", Duration.ofSeconds(10));
    BillerRouting v2Routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v2", Duration.ofSeconds(10));
    BillerRouting v3Routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v3", Duration.ofSeconds(10));

    assertEquals(electroV1, factory.adapterFor(v1Routing));
    assertEquals(electroV2, factory.adapterFor(v2Routing));
    BillerIntegrationException missing =
        assertThrows(BillerIntegrationException.class, () -> factory.adapterFor(v3Routing));
    assertEquals("BILLER_ADAPTER_MISSING", missing.getCode());
  }

  @Test
  void rejectsProviderWithoutAdapter() {
    BillerAdapterFactory factory = new BillerAdapterFactory(List.of(adapter("ELECTROCO", true)));
    BillerRouting routing =
        BillerTestFixtures.routing("AQUACO", "http://localhost", "soap11", Duration.ofSeconds(10));

    BillerIntegrationException exception =
        assertThrows(BillerIntegrationException.class, () -> factory.adapterFor(routing));

    assertEquals("BILLER_ADAPTER_MISSING", exception.getCode());
  }

  @Test
  void rejectsAdapterThatDoesNotSupportRouting() {
    BillerAdapter electroco = adapter("ELECTROCO", false);
    BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electroco));
    BillerRouting routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v1", Duration.ofSeconds(10));

    BillerIntegrationException exception =
        assertThrows(BillerIntegrationException.class, () -> factory.adapterFor(routing));
    assertEquals("BILLER_ADAPTER_MISSING", exception.getCode());
  }

  @Test
  void rejectsDuplicateProviderBeans() {
    assertThrows(
        IllegalStateException.class,
        () ->
            new BillerAdapterFactory(
                List.of(adapter("ELECTROCO", true), adapter("electroco", true))));
  }

  @Test
  void rejectsDuplicateProviderAndVersionBeans() {
    assertThrows(
        IllegalStateException.class,
        () ->
            new BillerAdapterFactory(
                List.of(adapter("ELECTROCO", "v2", true), adapter("electroco", "V2", true))));
  }

  @Test
  void rejectsBlankProviderCode() {
    assertThrows(
        IllegalStateException.class,
        () -> new BillerAdapterFactory(List.of(adapter("  ", true))));
  }

  @Test
  void rejectsAmbiguousAdaptersMatchingSameRouting() {
    BillerAdapter wildcard = adapter("ELECTROCO", null, true);
    BillerAdapter versioned = adapter("ELECTROCO", "v2", true);
    BillerAdapterFactory factory = new BillerAdapterFactory(List.of(wildcard, versioned));
    BillerRouting v2Routing =
        BillerTestFixtures.routing("ELECTROCO", "http://localhost", "v2", Duration.ofSeconds(10));

    assertThrows(IllegalStateException.class, () -> factory.adapterFor(v2Routing));
  }
}
