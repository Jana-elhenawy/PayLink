package com.paylink.biller.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.catalog.dto.CreateBillerRequest;
import com.paylink.biller.catalog.dto.CreateServiceRequest;
import com.paylink.biller.catalog.dto.UpdateBillerRequest;
import com.paylink.biller.catalog.dto.UpdateServiceRequest;
import com.paylink.biller.catalog.entity.BillerEntity;
import com.paylink.biller.catalog.entity.BillerServiceEntity;
import com.paylink.biller.catalog.repository.BillerRepository;
import com.paylink.biller.catalog.repository.BillerServiceRepository;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.exception.BillerCatalogException;
import com.paylink.biller.exception.BillerIntegrationException;
import com.paylink.biller.support.BillerTestFixtures;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BillerCatalogServiceTest {

  @Mock private BillerRepository billerRepository;
  @Mock private BillerServiceRepository serviceRepository;

  private BillerIntegrationProperties properties;
  private BillerCatalogService service;

  @BeforeEach
  void setUp() {
    properties = BillerTestFixtures.properties();
    service = new BillerCatalogService(billerRepository, serviceRepository, properties);
  }

  @Test
  void createBillerNormalizesCodeAndStartsActive() {
    BillerCatalogException notFound =
        assertThrows(BillerCatalogException.class, () -> service.getActiveBiller("electro"));
    assertEquals("BILLER_NOT_FOUND", notFound.getCode());

    when(billerRepository.save(any(BillerEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var response =
        service.createBiller(
            new CreateBillerRequest("electro", "ElectroCo", "UTILITY", "electroco"));

    assertEquals("ELECTRO", response.billerCode());
    assertEquals("ElectroCo", response.billerName());
    assertTrue(response.services().isEmpty());
    ArgumentCaptor<BillerEntity> captor = ArgumentCaptor.forClass(BillerEntity.class);
    verify(billerRepository).save(captor.capture());
    assertTrue(captor.getValue().isActive());
    assertEquals("ELECTROCO", captor.getValue().getProviderCode());
  }

  @Test
  void createBillerRejectsDuplicateCode() {
    when(billerRepository.existsByBillerCode("ELECTRO")).thenReturn(true);

    BillerCatalogException exception =
        assertThrows(
            BillerCatalogException.class,
            () ->
                service.createBiller(
                    new CreateBillerRequest("ELECTRO", "Duplicate", "UTILITY", "ELECTROCO")));

    assertEquals("INVALID_INPUT", exception.getCode());
    verify(billerRepository, never()).save(any());
  }

  @Test
  void createServiceValidatesAmountsAndRequiredFields() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(biller));

    CreateServiceRequest invalidRange =
        new CreateServiceRequest(
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            List.of("meter"),
            new BigDecimal("50"),
            new BigDecimal("10"),
            true);
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                BillerCatalogException.class, () -> service.createService("ELECTRO", invalidRange))
            .getCode());

    CreateServiceRequest tooPrecise =
        new CreateServiceRequest(
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            List.of("meter"),
            new BigDecimal("10.001"),
            new BigDecimal("50"),
            true);
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                BillerCatalogException.class, () -> service.createService("ELECTRO", tooPrecise))
            .getCode());

    CreateServiceRequest noFields =
        new CreateServiceRequest(
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            List.of(),
            BigDecimal.ONE,
            new BigDecimal("50"),
            true);
    assertEquals(
        "INVALID_INPUT",
        assertThrows(BillerCatalogException.class, () -> service.createService("ELECTRO", noFields))
            .getCode());
  }

  @Test
  void createServiceStoresExactDecimalLimitsAndFields() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(biller));
    when(serviceRepository.save(any(BillerServiceEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var response =
        service.createService(
            "ELECTRO",
            new CreateServiceRequest(
                "electricity",
                "Electricity",
                "UTILITY",
                List.of("meter", "area"),
                new BigDecimal("10.5"),
                new BigDecimal("500.25"),
                true));

    assertEquals("ELECTRICITY", response.serviceCode());
    assertEquals(List.of("METER", "AREA"), response.requiredFields());
    assertEquals(new BigDecimal("10.50"), response.minAmount());
    assertEquals(new BigDecimal("500.25"), response.maxAmount());
  }

  @Test
  void disabledBillerAndServiceProduceBillerDisabled() {
    BillerEntity disabledBiller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", false);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(disabledBiller));
    assertEquals(
        "BILLER_DISABLED",
        assertThrows(BillerCatalogException.class, () -> service.getActiveBiller("ELECTRO"))
            .getCode());

    BillerEntity activeBiller = BillerTestFixtures.biller("AQUA", "AQUACO", true);
    BillerServiceEntity disabledService =
        BillerTestFixtures.service(activeBiller, "WATER", "10", "100", false);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("AQUA", "WATER"))
        .thenReturn(Optional.of(disabledService));
    assertEquals(
        "BILLER_DISABLED",
        assertThrows(BillerCatalogException.class, () -> service.getActiveService("AQUA", "WATER"))
            .getCode());
  }

  @Test
  void routingForReturnsNonSecretRoutingFromConfiguration() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    BillerServiceEntity entity =
        BillerTestFixtures.service(biller, "ELECTRICITY", "10", "100", true);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("ELECTRO", "ELECTRICITY"))
        .thenReturn(Optional.of(entity));

    BillerRouting routing = service.routingFor("electro", "electricity");

    assertEquals("ELECTROCO", routing.providerCode());
    assertEquals("v2", routing.apiVersion());
    assertEquals(Duration.ofSeconds(10), routing.timeout());
    assertEquals("ELECTROCO_SIGNING_SECRET", routing.credentialReference());
    assertFalse(routing.credentialReference().contains("test-signing-secret"));
  }

  @Test
  void routingForMissingProviderConfigurationFailsClearly() {
    BillerEntity biller = BillerTestFixtures.biller("NEWBILLER", "UNCONFIGURED", true);
    BillerServiceEntity entity = BillerTestFixtures.service(biller, "SERVICE", "10", "100", true);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("NEWBILLER", "SERVICE"))
        .thenReturn(Optional.of(entity));

    BillerIntegrationException exception =
        assertThrows(
            BillerIntegrationException.class, () -> service.routingFor("NEWBILLER", "SERVICE"));

    assertEquals("BILLER_CONFIG_MISSING", exception.getCode());
  }

  @Test
  void nullOrBlankCodesAreCatalogValidationErrors() {
    BillerCatalogException nullBiller =
        assertThrows(BillerCatalogException.class, () -> service.routingFor(null, "ELECTRICITY"));
    assertEquals("INVALID_INPUT", nullBiller.getCode());

    BillerCatalogException blankService =
        assertThrows(BillerCatalogException.class, () -> service.routingFor("ELECTRO", "  "));
    assertEquals("INVALID_INPUT", blankService.getCode());
  }

  @Test
  void invalidRoutingConfigurationBecomesIntegrationErrorNot500() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    BillerServiceEntity entity =
        BillerTestFixtures.service(biller, "ELECTRICITY", "10", "100", true);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("ELECTRO", "ELECTRICITY"))
        .thenReturn(Optional.of(entity));
    // blank base URL makes BillerRouting constructor throw IllegalArgumentException
    properties.getProviders().get("ELECTROCO").setBaseUrl("");

    BillerIntegrationException exception =
        assertThrows(
            BillerIntegrationException.class,
            () -> service.routingFor("ELECTRO", "ELECTRICITY"));

    assertEquals("BILLER_CONFIG_INVALID", exception.getCode());
  }

  @Test
  void routingForStatusQueryAllowsDisabledBillerButNotMissingBiller() {
    BillerEntity disabledBiller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", false);
    BillerServiceEntity disabledService =
        BillerTestFixtures.service(disabledBiller, "ELECTRICITY", "10", "100", false);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("ELECTRO", "ELECTRICITY"))
        .thenReturn(Optional.of(disabledService));

    BillerRouting routing = service.routingForStatusQuery("ELECTRO", "ELECTRICITY");
    assertEquals("ELECTROCO", routing.providerCode());

    when(serviceRepository.findByBillerBillerCodeAndServiceCode("MISSING", "X"))
        .thenReturn(Optional.empty());
    assertEquals(
        "BILLER_NOT_FOUND",
        assertThrows(
                BillerCatalogException.class, () -> service.routingForStatusQuery("MISSING", "X"))
            .getCode());
  }

  @Test
  void updateServiceCanDisableAndRejectsNullLimits() {
    BillerEntity biller = BillerTestFixtures.biller("AQUA", "AQUACO", true);
    BillerServiceEntity entity = BillerTestFixtures.service(biller, "WATER", "10", "100", true);
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("AQUA", "WATER"))
        .thenReturn(Optional.of(entity));
    when(serviceRepository.save(any(BillerServiceEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var disabled =
        service.updateService(
            "AQUA",
            "WATER",
            new UpdateServiceRequest(
                "Water",
                "UTILITY",
                List.of("account"),
                new BigDecimal("10"),
                new BigDecimal("100"),
                false,
                false));
    assertFalse(disabled.inquirySupported() || entity.isActive());

    UpdateServiceRequest nullLimits =
        new UpdateServiceRequest("Water", "UTILITY", List.of("account"), null, null, null, null);
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                BillerCatalogException.class,
                () -> service.updateService("AQUA", "WATER", nullLimits))
            .getCode());
  }

  @Test
  void updateServiceRejectsDuplicateNameWithinSameBiller() {
    BillerEntity biller = BillerTestFixtures.biller("AQUA", "AQUACO", true);
    BillerServiceEntity entity = BillerTestFixtures.service(biller, "WATER", "10", "100", true);
    entity.setServiceName("Water");
    when(serviceRepository.findByBillerBillerCodeAndServiceCode("AQUA", "WATER"))
        .thenReturn(Optional.of(entity));
    when(serviceRepository.existsByBillerBillerCodeAndServiceName("AQUA", "Other Name"))
        .thenReturn(true);

    BillerCatalogException exception =
        assertThrows(
            BillerCatalogException.class,
            () ->
                service.updateService(
                    "AQUA",
                    "WATER",
                    new UpdateServiceRequest(
                        "Other Name",
                        "UTILITY",
                        List.of("account"),
                        new BigDecimal("10"),
                        new BigDecimal("100"),
                        true,
                        true)));

    assertEquals("INVALID_INPUT", exception.getCode());
    verify(serviceRepository, never()).save(any());
  }

  @Test
  void updateBillerModifiesMetadataDisablesAndRejectsUnknown() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(biller));
    when(billerRepository.save(any(BillerEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var updated =
        service.updateBiller(
            "electro",
            new UpdateBillerRequest("ElectroCo v2", "ELECTRICITY", "electroco", false));

    assertEquals("ElectroCo v2", updated.billerName());
    assertEquals("ELECTRICITY", updated.billerType());
    assertEquals("ELECTROCO", biller.getProviderCode());
    assertFalse(biller.isActive());

    when(billerRepository.findByBillerCode("MISSING")).thenReturn(Optional.empty());
    BillerCatalogException notFound =
        assertThrows(
            BillerCatalogException.class,
            () ->
                service.updateBiller(
                    "MISSING",
                    new UpdateBillerRequest("Missing", "UTILITY", "ELECTROCO", true)));
    assertEquals("BILLER_NOT_FOUND", notFound.getCode());
  }

  @Test
  void createServiceRejectsNonPositiveAmounts() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(biller));

    CreateServiceRequest zeroMin =
        new CreateServiceRequest(
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            List.of("meter"),
            BigDecimal.ZERO,
            new BigDecimal("50"),
            true);
    assertEquals(
        "INVALID_INPUT",
        assertThrows(
                BillerCatalogException.class, () -> service.createService("ELECTRO", zeroMin))
            .getCode());
  }

  @Test
  void listActiveExposesOnlyActiveServices() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    biller.getServices().add(BillerTestFixtures.service(biller, "ACTIVE", "10", "100", true));
    biller.getServices().add(BillerTestFixtures.service(biller, "INACTIVE", "10", "100", false));
    when(billerRepository.findByActiveTrueOrderByBillerNameAsc()).thenReturn(List.of(biller));

    var result = service.listActive();

    assertEquals(1, result.size());
    assertEquals(1, result.get(0).services().size());
    assertEquals("ACTIVE", result.get(0).services().get(0).serviceCode());
  }

  @Test
  void createServiceRejectsBlankEntriesInRequiredFields() {
    BillerEntity biller = BillerTestFixtures.biller("ELECTRO", "ELECTROCO", true);
    when(billerRepository.findByBillerCode("ELECTRO")).thenReturn(Optional.of(biller));

    CreateServiceRequest blankField =
        new CreateServiceRequest(
            "ELECTRICITY",
            "Electricity",
            "UTILITY",
            java.util.Arrays.asList("METER", "  "),
            new BigDecimal("10.00"),
            new BigDecimal("50.00"),
            true);
    BillerCatalogException exception =
        assertThrows(
            BillerCatalogException.class, () -> service.createService("ELECTRO", blankField));
    assertEquals("INVALID_INPUT", exception.getCode());
  }
}
