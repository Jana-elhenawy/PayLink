package com.paylink.biller.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;

/** Admin request to register one service under an existing biller. */
@Schema(description = "Request to register a new service under an existing biller")
public record CreateServiceRequest(
    @Schema(
            description = "Unique uppercase service code (2-50 chars)",
            example = "ELECTRICITY",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        @Pattern(regexp = "[A-Z0-9_]{2,50}")
        String serviceCode,
    @Schema(
            description = "Display name of the service",
            example = "Electricity Bill",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String serviceName,
    @Schema(
            description = "Fee/service category (UTILITY, MOBILE_TOPUP, INTERNET)",
            example = "UTILITY",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank
        String serviceCategory,
    @Schema(
            description = "Non-empty list of required customer input field names",
            example = "[\"METER_NUMBER\"]",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty
        List<@NotBlank String> requiredFields,
    @Schema(
            description = "Minimum allowed bill amount in EGP (DECIMAL(19,2), >= 0.01)",
            example = "5.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @DecimalMin("0.01")
        BigDecimal minAmount,
    @Schema(
            description = "Maximum allowed bill amount in EGP (DECIMAL(19,2), >= 0.01)",
            example = "10000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @DecimalMin("0.01")
        BigDecimal maxAmount,
    @Schema(description = "Whether pre-payment bill inquiry is supported", example = "true")
        boolean inquirySupported) {}
