package com.dellivery.ndrrescue.action.dto;

public record AddressCorrectionRequest(
        String line1,
        String landmark,
        String city,
        String pincode
) {
}
