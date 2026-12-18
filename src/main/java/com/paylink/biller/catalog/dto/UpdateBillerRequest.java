package com.paylink.biller.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Admin request to edit or disable a biller. */
public record UpdateBillerRequest(
    @NotBlank String billerName,
    @NotBlank String billerType,
    @NotBlank @Pattern(regexp = "[A-Z0-9_]{2,50}") String providerCode,
    Boolean active) {}
