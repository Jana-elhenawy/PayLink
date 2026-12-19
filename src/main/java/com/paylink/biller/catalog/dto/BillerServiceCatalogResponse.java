package com.paylink.biller.catalog.dto;

import java.math.BigDecimal;
import java.util.List;

/** Catalog view of a biller service. Never exposes provider credentials. */
public record BillerServiceCatalogResponse(
    String billerCode,
    String billerName,
    String billerType,
    String serviceCode,
    String serviceName,
    String serviceCategory,
    List<String> requiredFields,
    BigDecimal minAmount,
    BigDecimal maxAmount,
    boolean inquirySupported,
    boolean active) {}
