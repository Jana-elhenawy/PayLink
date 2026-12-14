package com.paylink.biller.catalog.dto;

import jakarta.validation.constraints.NotBlank;

/** Admin request to edit or disable a biller. */
public record UpdateBillerRequest(
    @NotBlank String billerName,
    @NotBlank String billerType,
    @NotBlank String providerCode,
    Boolean active) {}
