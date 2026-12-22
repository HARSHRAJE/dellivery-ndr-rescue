package com.dellivery.ndrrescue.shipment.dto;

public record ShipmentResponse(
        String awb,
        String brand,
        String customerName,
        String customerPhone,
        String preferredLanguage,
        String paymentMode,
        String codAmount,
        String addressLine1,
        String city,
        String pincode
) {
}
