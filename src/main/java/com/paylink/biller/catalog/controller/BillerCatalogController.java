package com.paylink.biller.catalog.controller;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only catalog API used by customers by the payment flow. */
@RestController
@RequestMapping("/api/v1/billers")
public class BillerCatalogController {

  private final BillerCatalogService catalogService;

  public BillerCatalogController(BillerCatalogService catalogService) {
    this.catalogService = catalogService;
  }

  @GetMapping
  public List<BillerCatalogResponse> activeBillers() {
    return catalogService.listActive();
  }

  @GetMapping("/{billerCode}")
  public BillerCatalogResponse biller(@PathVariable String billerCode) {
    return catalogService.getActiveBiller(billerCode);
  }

  @GetMapping("/{billerCode}/services/{serviceCode}")
  public BillerServiceCatalogResponse service(
      @PathVariable String billerCode, @PathVariable String serviceCode) {
    return catalogService.getActiveService(billerCode, serviceCode);
  }
}
