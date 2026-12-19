package com.paylink.biller.catalog.service;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages the biller catalog and resolves non-secret routing data for the payment flow. */
@Service
@Transactional
public class BillerCatalogService {

  private final BillerRepository billerRepository;
  private final BillerServiceRepository serviceRepository;
  private final BillerIntegrationProperties properties;

  public BillerCatalogService(
      BillerRepository billerRepository,
      BillerServiceRepository serviceRepository,
      BillerIntegrationProperties properties) {
    this.billerRepository = billerRepository;
    this.serviceRepository = serviceRepository;
    this.properties = properties;
  }

  @Transactional(readOnly = true)
  public List<BillerCatalogResponse> listActive() {
    return billerRepository.findByActiveTrueOrderByBillerNameAsc().stream()
        .map(this::toBillerResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<BillerCatalogResponse> listAll() {
    return billerRepository.findAll().stream().map(this::toBillerResponseAll).toList();
  }

  @Transactional(readOnly = true)
  public BillerCatalogResponse getActiveBiller(String billerCode) {
    BillerEntity biller = requireActiveBiller(normalize(billerCode));
    return toBillerResponse(biller);
  }

  @Transactional(readOnly = true)
  public BillerCatalogResponse getBiller(String billerCode) {
    BillerEntity biller = requireBiller(normalize(billerCode));
    return toBillerResponseAll(biller);
  }

  @Transactional(readOnly = true)
  public BillerServiceCatalogResponse getActiveService(String billerCode, String serviceCode) {
    return toServiceResponse(requireActiveService(normalize(billerCode), normalize(serviceCode)));
  }

  /**
   * Returns routing for status re-query of an already initiated payment.
   *
   * <p>Unlike {@link #routingFor(String, String)}, this permits disabled biller/service records so
   * UNKNOWN payments can be resolved. It never permits new inquiry/payment routing.
   */
  @Transactional(readOnly = true)
  public BillerRouting routingForStatusQuery(String billerCode, String serviceCode) {
    return buildRouting(requireService(normalize(billerCode), normalize(serviceCode)));
  }

  /** Returns the routing record used by adapters. It contains no credential value. */
  @Transactional(readOnly = true)
  public BillerRouting routingFor(String billerCode, String serviceCode) {
    return buildRouting(requireActiveService(normalize(billerCode), normalize(serviceCode)));
  }

  private BillerRouting buildRouting(BillerServiceEntity service) {
    String providerCode = normalize(service.getBiller().getProviderCode());
    BillerIntegrationProperties.Provider provider;
    try {
      provider = properties.provider(providerCode);
    } catch (IllegalArgumentException ex) {
      throw new BillerIntegrationException(
          "BILLER_CONFIG_MISSING",
          "No provider configuration is registered for " + providerCode,
          HttpStatus.SERVICE_UNAVAILABLE);
    }
    try {
      return new BillerRouting(
          providerCode,
          provider.getBaseUrl(),
          provider.getApiVersion(),
          provider.getTimeout() != null ? provider.getTimeout() : properties.getDefaultTimeout(),
          provider.getCredentialReference());
    } catch (IllegalArgumentException ex) {
      throw new BillerIntegrationException(
          "BILLER_CONFIG_INVALID",
          "Provider configuration is invalid for " + providerCode,
          HttpStatus.SERVICE_UNAVAILABLE);
    }
  }

  public BillerCatalogResponse createBiller(CreateBillerRequest request) {
    String code = normalize(request.billerCode());
    if (billerRepository.existsByBillerCode(code)) {
      throw BillerCatalogException.invalid("Biller code already exists: " + code);
    }
    Instant now = Instant.now();
    BillerEntity biller = new BillerEntity();
    biller.setBillerId(UUID.randomUUID());
    biller.setBillerCode(code);
    biller.setBillerName(request.billerName().trim());
    biller.setBillerType(request.billerType().trim());
    biller.setProviderCode(normalize(request.providerCode()));
    biller.setActive(true);
    biller.setCreatedAt(now);
    biller.setUpdatedAt(now);
    return toBillerResponse(billerRepository.save(biller));
  }

  public BillerCatalogResponse updateBiller(String billerCode, UpdateBillerRequest request) {
    BillerEntity biller = requireBiller(normalize(billerCode));
    biller.setBillerName(request.billerName().trim());
    biller.setBillerType(request.billerType().trim());
    biller.setProviderCode(normalize(request.providerCode()));
    if (request.active() != null) {
      biller.setActive(request.active());
    }
    biller.setUpdatedAt(Instant.now());
    return toBillerResponse(billerRepository.save(biller));
  }

  public BillerServiceCatalogResponse createService(
      String billerCode, CreateServiceRequest request) {
    BillerEntity biller = requireBiller(normalize(billerCode));
    String code = normalize(request.serviceCode());
    validateServiceInput(
        request.serviceName(),
        request.serviceCategory(),
        request.requiredFields(),
        request.minAmount(),
        request.maxAmount());
    if (serviceRepository.existsByBillerBillerCodeAndServiceCode(biller.getBillerCode(), code)) {
      throw BillerCatalogException.invalid("Service code already exists: " + code);
    }
    if (serviceRepository.existsByBillerBillerCodeAndServiceName(
        biller.getBillerCode(), request.serviceName().trim())) {
      throw BillerCatalogException.invalid(
          "Service name already exists for biller " + biller.getBillerCode());
    }
    Instant now = Instant.now();
    BillerServiceEntity service = new BillerServiceEntity();
    service.setServiceId(UUID.randomUUID());
    service.setBiller(biller);
    service.setServiceCode(code);
    service.setServiceName(request.serviceName().trim());
    service.setServiceCategory(request.serviceCategory().trim());
    service.setRequiredFields(joinFields(request.requiredFields()));
    service.setMinAmount(request.minAmount().setScale(2, RoundingMode.UNNECESSARY));
    service.setMaxAmount(request.maxAmount().setScale(2, RoundingMode.UNNECESSARY));
    service.setActive(true);
    service.setInquirySupported(request.inquirySupported());
    service.setCreatedAt(now);
    service.setUpdatedAt(now);
    return toServiceResponse(serviceRepository.save(service));
  }

  public BillerServiceCatalogResponse updateService(
      String billerCode, String serviceCode, UpdateServiceRequest request) {
    BillerServiceEntity service = requireService(normalize(billerCode), normalize(serviceCode));
    validateServiceInput(
        request.serviceName(),
        request.serviceCategory(),
        request.requiredFields(),
        request.minAmount(),
        request.maxAmount());
    String normalizedName = request.serviceName().trim();
    if (!service.getServiceName().equalsIgnoreCase(normalizedName)
        && serviceRepository.existsByBillerBillerCodeAndServiceName(
            service.getBiller().getBillerCode(), normalizedName)) {
      throw BillerCatalogException.invalid(
          "Service name already exists for biller " + service.getBiller().getBillerCode());
    }
    service.setServiceName(normalizedName);
    service.setServiceCategory(request.serviceCategory().trim());
    service.setRequiredFields(joinFields(request.requiredFields()));
    service.setMinAmount(request.minAmount().setScale(2, RoundingMode.UNNECESSARY));
    service.setMaxAmount(request.maxAmount().setScale(2, RoundingMode.UNNECESSARY));
    if (request.inquirySupported() != null) {
      service.setInquirySupported(request.inquirySupported());
    }
    if (request.active() != null) {
      service.setActive(request.active());
    }
    service.setUpdatedAt(Instant.now());
    return toServiceResponse(serviceRepository.save(service));
  }

  private BillerEntity requireActiveBiller(String billerCode) {
    BillerEntity biller = requireBiller(billerCode);
    if (!biller.isActive()) {
      throw BillerCatalogException.disabled(billerCode);
    }
    return biller;
  }

  private BillerEntity requireBiller(String billerCode) {
    return billerRepository
        .findByBillerCode(billerCode)
        .orElseThrow(() -> BillerCatalogException.notFound(billerCode));
  }

  private BillerServiceEntity requireActiveService(String billerCode, String serviceCode) {
    BillerServiceEntity service = requireService(billerCode, serviceCode);
    if (!service.getBiller().isActive() || !service.isActive()) {
      throw BillerCatalogException.disabled(billerCode + "/" + serviceCode);
    }
    return service;
  }

  private BillerServiceEntity requireService(String billerCode, String serviceCode) {
    return serviceRepository
        .findByBillerBillerCodeAndServiceCode(billerCode, serviceCode)
        .orElseGet(
            () -> {
              // Distinguish missing biller from unsupported service for clearer validation.
              if (billerRepository.findByBillerCode(billerCode).isEmpty()) {
                throw BillerCatalogException.notFound(billerCode);
              }
              throw BillerCatalogException.unsupportedService(billerCode, serviceCode);
            });
  }

  private static void validateServiceInput(
      String name,
      String category,
      List<String> requiredFields,
      BigDecimal minAmount,
      BigDecimal maxAmount) {
    if (name == null || name.isBlank()) {
      throw BillerCatalogException.invalid("Service name must not be blank");
    }
    if (category == null || category.isBlank()) {
      throw BillerCatalogException.invalid("Service category must not be blank");
    }
    if (requiredFields == null
        || requiredFields.isEmpty()
        || requiredFields.stream().anyMatch(field -> field == null || field.isBlank())) {
      throw BillerCatalogException.invalid("At least one non-blank required input field is needed");
    }
    if (minAmount == null || maxAmount == null) {
      throw BillerCatalogException.invalid("Minimum and maximum amounts are required");
    }
    if (minAmount.compareTo(BigDecimal.ZERO) <= 0 || maxAmount.compareTo(BigDecimal.ZERO) <= 0) {
      throw BillerCatalogException.invalid("Minimum and maximum amounts must be positive");
    }
    if (minAmount.compareTo(maxAmount) > 0) {
      throw BillerCatalogException.invalid("Minimum amount must not exceed maximum amount");
    }
    if (hasMoreThanTwoDecimals(minAmount) || hasMoreThanTwoDecimals(maxAmount)) {
      throw BillerCatalogException.invalid("Amount limits must have at most two decimal places");
    }
  }

  private static boolean hasMoreThanTwoDecimals(BigDecimal value) {
    return value.stripTrailingZeros().scale() > 2;
  }

  private static String joinFields(List<String> fields) {
    return String.join(
        ",", fields.stream().map(String::trim).map(BillerCatalogService::normalize).toList());
  }

  private static List<String> splitFields(String value) {
    return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
  }

  private static String normalize(String value) {
    if (value == null || value.isBlank()) {
      throw BillerCatalogException.invalid("Biller/service code must not be blank");
    }
    return value.trim().toUpperCase(Locale.ROOT);
  }

  private BillerCatalogResponse toBillerResponse(BillerEntity biller) {
    return new BillerCatalogResponse(
        biller.getBillerCode(),
        biller.getBillerName(),
        biller.getBillerType(),
        biller.getProviderCode(),
        biller.isActive(),
        biller.getServices().stream()
            .filter(BillerServiceEntity::isActive)
            .map(this::toServiceResponse)
            .toList());
  }

  private BillerCatalogResponse toBillerResponseAll(BillerEntity biller) {
    return new BillerCatalogResponse(
        biller.getBillerCode(),
        biller.getBillerName(),
        biller.getBillerType(),
        biller.getProviderCode(),
        biller.isActive(),
        biller.getServices().stream().map(this::toServiceResponse).toList());
  }

  private BillerServiceCatalogResponse toServiceResponse(BillerServiceEntity service) {
    return new BillerServiceCatalogResponse(
        service.getBiller().getBillerCode(),
        service.getBiller().getBillerName(),
        service.getBiller().getBillerType(),
        service.getServiceCode(),
        service.getServiceName(),
        service.getServiceCategory(),
        splitFields(service.getRequiredFields()),
        service.getMinAmount(),
        service.getMaxAmount(),
        service.isInquirySupported(),
        service.isActive());
  }
}
