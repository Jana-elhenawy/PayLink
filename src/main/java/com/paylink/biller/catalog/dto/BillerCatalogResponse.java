package com.paylink.biller.catalog.dto;

import java.util.List;

/** Public catalog view of one biller and its active services. */
public record BillerCatalogResponse(
    String billerCode,
    String billerName,
    String billerType,
    List<BillerServiceCatalogResponse> services) {}
