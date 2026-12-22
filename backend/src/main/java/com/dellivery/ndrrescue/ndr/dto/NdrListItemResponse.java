package com.dellivery.ndrrescue.ndr.dto;

public record NdrListItemResponse(
        String ndrId,
        String awb,
        String brand,
        String reasonCode,
        Integer attemptNo,
        String paymentMode,
        String status,
        String customerName,
        String city,
        String pincode
) {
}
