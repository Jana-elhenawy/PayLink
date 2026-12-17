package com.paylink.biller.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/** Admin request to edit or disable one biller service. */
public record UpdateServiceRequest(
    @NotBlank String serviceName,
    @NotBlank String serviceCategory,
    @NotEmpty List<@NotBlank String> requiredFields,
    @NotNull @DecimalMin("0.01") BigDecimal minAmount,
    @NotNull @DecimalMin("0.01") BigDecimal maxAmount,
    Boolean inquirySupported,
    Boolean active) {}
