package com.dellivery.ndrrescue.serviceability.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateServiceabilityRequest(
        @NotNull Boolean serviceable,
        @NotNull Boolean codAvailable,
        @NotNull Boolean prepaidAvailable
) {
}
