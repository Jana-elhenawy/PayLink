package com.paylink.biller.catalog.controller;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only catalog API used by customers by the payment flow. */
@RestController
@RequireRole({AccountRole.CUSTOMER, AccountRole.AGENT})
@RequestMapping("/api/v1/billers")
@Tag(name = "Biller Catalog", description = "Read-only active biller and service catalog.")
public class BillerCatalogController {

  private final BillerCatalogService catalogService;

  public BillerCatalogController(BillerCatalogService catalogService) {
    this.catalogService = catalogService;
  }

  @Operation(
      summary = "List active billers",
      description = "Returns billers currently available for payment.")
  @GetMapping
  public List<BillerCatalogResponse> activeBillers() {
    return catalogService.listActive();
  }

  @Operation(summary = "Get active biller", description = "Returns an active biller by its code.")
  @GetMapping("/{billerCode}")
  public BillerCatalogResponse biller(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode) {
    return catalogService.getActiveBiller(billerCode);
  }

  @Operation(
      summary = "Get active biller service",
      description = "Returns an active service for a biller.")
  @GetMapping("/{billerCode}/services/{serviceCode}")
  public BillerServiceCatalogResponse service(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode,
      @Parameter(description = "Service code", required = true) @PathVariable String serviceCode) {
    return catalogService.getActiveService(billerCode, serviceCode);
  }
}
