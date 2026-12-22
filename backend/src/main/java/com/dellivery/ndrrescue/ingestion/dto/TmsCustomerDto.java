package com.dellivery.ndrrescue.ingestion.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TmsCustomerDto(
        String name,
        String phone,
        @JsonProperty("preferred_language") String preferredLanguage
) {}
