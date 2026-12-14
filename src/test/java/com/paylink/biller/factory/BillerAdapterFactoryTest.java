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
    BillerAdapter adapter = mock(BillerAdapter.class);
    when(adapter.providerCode()).thenReturn(providerCode);
    when(adapter.supports(org.mockito.ArgumentMatchers.any())).thenReturn(supports);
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

    assertThrows(BillerIntegrationException.class, () -> factory.adapterFor(routing));
  }

  @Test
  void rejectsDuplicateProviderBeans() {
    assertThrows(
        IllegalStateException.class,
        () ->
            new BillerAdapterFactory(
                List.of(adapter("ELECTROCO", true), adapter("electroco", true))));
  }
}
