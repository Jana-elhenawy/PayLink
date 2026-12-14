package com.paylink.biller.catalog.controller;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.dto.CreateBillerRequest;
import com.paylink.biller.catalog.dto.CreateServiceRequest;
import com.paylink.biller.catalog.dto.UpdateBillerRequest;
import com.paylink.biller.catalog.dto.UpdateServiceRequest;
import com.paylink.biller.catalog.service.BillerCatalogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrative catalog API.
 *
 * <p>Authorization is intentionally not enforced here because PayLink has no security module yet.
 * Shrouk's admin module must protect these paths when it is integrated (AC-06.6).
 */
@RestController
@RequestMapping("/api/v1/admin/billers")
public class BillerCatalogAdminController {

  private final BillerCatalogService catalogService;

  public BillerCatalogAdminController(BillerCatalogService catalogService) {
    this.catalogService = catalogService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public BillerCatalogResponse createBiller(@Valid @RequestBody CreateBillerRequest request) {
    return catalogService.createBiller(request);
  }

  @PutMapping("/{billerCode}")
  public BillerCatalogResponse updateBiller(
      @PathVariable String billerCode, @Valid @RequestBody UpdateBillerRequest request) {
    return catalogService.updateBiller(billerCode, request);
  }

  @PostMapping("/{billerCode}/services")
  @ResponseStatus(HttpStatus.CREATED)
  public BillerServiceCatalogResponse createService(
      @PathVariable String billerCode, @Valid @RequestBody CreateServiceRequest request) {
    return catalogService.createService(billerCode, request);
  }

  @PutMapping("/{billerCode}/services/{serviceCode}")
  public BillerServiceCatalogResponse updateService(
      @PathVariable String billerCode,
      @PathVariable String serviceCode,
      @Valid @RequestBody UpdateServiceRequest request) {
    return catalogService.updateService(billerCode, serviceCode, request);
  }
}
