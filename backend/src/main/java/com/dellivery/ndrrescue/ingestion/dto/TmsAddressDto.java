package com.dellivery.ndrrescue.ingestion.dto;

public record TmsAddressDto(
        String line1,
        String city,
        String pincode
) {}
