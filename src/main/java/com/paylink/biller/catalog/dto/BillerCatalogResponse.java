package com.paylink.biller.catalog.dto;

import java.util.List;

/** Catalog view of a biller and its services. */
public record BillerCatalogResponse(
    String billerCode,
    String billerName,
    String billerType,
    String providerCode,
    boolean active,
    List<BillerServiceCatalogResponse> services) {}
