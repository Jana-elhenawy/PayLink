package com.paylink.biller.catalog.controller;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.common.exception.ApiErrorResponse;
import com.paylink.common.security.RequireRole;
import com.paylink.domain.account.AccountRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
      operationId = "listActiveBillers",
      summary = "List active billers",
      description =
          "Returns billers currently available for payment. Requires CUSTOMER or AGENT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Active billers returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping
  public List<BillerCatalogResponse> activeBillers() {
    return catalogService.listActive();
  }

  @Operation(
      operationId = "getActiveBiller",
      summary = "Get active biller",
      description =
          "Returns an active biller by its code. Requires CUSTOMER or AGENT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "BILLER_NOT_FOUND — active biller not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{billerCode}")
  public BillerCatalogResponse biller(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode) {
    return catalogService.getActiveBiller(billerCode);
  }

  @Operation(
      operationId = "getActiveBillerService",
      summary = "Get active biller service",
      description =
          "Returns an active service for a biller. Requires CUSTOMER or AGENT role via X-Caller-Id.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Service returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not CUSTOMER or AGENT",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "SERVICE_NOT_FOUND — active biller or service not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{billerCode}/services/{serviceCode}")
  public BillerServiceCatalogResponse service(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode,
      @Parameter(description = "Service code", required = true) @PathVariable String serviceCode) {
    return catalogService.getActiveService(billerCode, serviceCode);
  }
}
