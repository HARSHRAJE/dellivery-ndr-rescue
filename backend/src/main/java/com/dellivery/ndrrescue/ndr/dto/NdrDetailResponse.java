package com.dellivery.ndrrescue.ndr.dto;

public record NdrDetailResponse(
        String ndrId,
        String awb,
        String brand,
        String reasonCode,
        String courierRemark,
        Integer attemptNo,
        String attemptedAt,
        String status,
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
