package com.paylink.biller.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;

/** Admin request to register one service under an existing biller. */
public record CreateServiceRequest(
    @NotBlank @Pattern(regexp = "[A-Z0-9_]{2,50}") String serviceCode,
    @NotBlank String serviceName,
    @NotBlank String serviceCategory,
    @NotEmpty List<@NotBlank String> requiredFields,
    @NotNull @DecimalMin("0.01") BigDecimal minAmount,
    @NotNull @DecimalMin("0.01") BigDecimal maxAmount,
    boolean inquirySupported) {

  public CreateServiceRequest {
    if (minAmount == null || maxAmount == null) {
      throw new IllegalArgumentException("Amount limits must not be null");
    }
  }
}
