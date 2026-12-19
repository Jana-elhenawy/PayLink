package com.paylink.biller.catalog.controller;

import com.paylink.biller.catalog.dto.BillerCatalogResponse;
import com.paylink.biller.catalog.dto.BillerServiceCatalogResponse;
import com.paylink.biller.catalog.dto.CreateBillerRequest;
import com.paylink.biller.catalog.dto.CreateServiceRequest;
import com.paylink.biller.catalog.dto.UpdateBillerRequest;
import com.paylink.biller.catalog.dto.UpdateServiceRequest;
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
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Administrative catalog API restricted to ADMIN accounts. */
@RestController
@RequireRole({AccountRole.ADMIN})
@RequestMapping("/api/v1/admin/billers")
@Tag(
    name = "Biller Catalog Administration",
    description = "Create and update billers and services. Access is restricted to ADMIN accounts.")
public class BillerCatalogAdminController {

  private final BillerCatalogService catalogService;

  public BillerCatalogAdminController(BillerCatalogService catalogService) {
    this.catalogService = catalogService;
  }

  @Operation(
      summary = "List all billers",
      description = "Returns all billers including inactive ones, with their services. ADMIN only.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Billers returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping
  public List<BillerCatalogResponse> listAll() {
    return catalogService.listAll();
  }

  @Operation(
      summary = "Get biller by code",
      description = "Returns a biller (including inactive) and its services. ADMIN only.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller returned"),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "BILLER_NOT_FOUND — billerCode not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @GetMapping("/{billerCode}")
  public BillerCatalogResponse getBiller(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode) {
    return catalogService.getBiller(billerCode);
  }

  @Operation(
      summary = "Create biller",
      description =
          "Creates a biller from the validated request body. Returns the created catalog representation.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Biller created"),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation or processing error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public BillerCatalogResponse createBiller(@Valid @RequestBody CreateBillerRequest request) {
    return catalogService.createBiller(request);
  }

  @Operation(
      summary = "Update biller",
      description = "Updates the biller identified by billerCode.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller updated"),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation or processing error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "BILLER_NOT_FOUND — billerCode not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PutMapping("/{billerCode}")
  public BillerCatalogResponse updateBiller(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode,
      @Valid @RequestBody UpdateBillerRequest request) {
    return catalogService.updateBiller(billerCode, request);
  }

  @Operation(
      summary = "Create biller service",
      description = "Creates a service under the biller identified by billerCode.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Service created"),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation or processing error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "BILLER_NOT_FOUND — billerCode not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping("/{billerCode}/services")
  @ResponseStatus(HttpStatus.CREATED)
  public BillerServiceCatalogResponse createService(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode,
      @Valid @RequestBody CreateServiceRequest request) {
    return catalogService.createService(billerCode, request);
  }

  @Operation(
      summary = "Update biller service",
      description = "Updates the service identified by billerCode and serviceCode.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Service updated"),
    @ApiResponse(
        responseCode = "400",
        description = "Request validation or processing error",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "AUTHENTICATION_REQUIRED — missing or invalid X-Caller-Id",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "ACCESS_DENIED — caller role is not ADMIN",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "SERVICE_NOT_FOUND — billerCode or serviceCode not found",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PutMapping("/{billerCode}/services/{serviceCode}")
  public BillerServiceCatalogResponse updateService(
      @Parameter(description = "Biller code", required = true) @PathVariable String billerCode,
      @Parameter(description = "Service code", required = true) @PathVariable String serviceCode,
      @Valid @RequestBody UpdateServiceRequest request) {
    return catalogService.updateService(billerCode, serviceCode, request);
  }
}
