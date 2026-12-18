package com.paylink.biller.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Admin request to register a biller. */
@Schema(description = "Request to register a new biller in the catalog")
public record CreateBillerRequest(
    @Schema(
            description = "Unique uppercase biller code (2-50 chars)",
            example = "ELECTROCO",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "[A-Z0-9_]{2,50}")
        String billerCode,
    @Schema(
            description = "Display name of the biller",
            example = "ElectroCo",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String billerName,
    @Schema(
            description = "Biller category/type (e.g. UTILITY, MOBILE, INTERNET)",
            example = "UTILITY",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String billerType,
    @Schema(
            description = "Provider routing code matching configured adapter",
            example = "ELECTROCO",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "[A-Z0-9_]{2,50}")
        String providerCode) {}
