package com.dellivery.ndrrescue.serviceability.dto;

import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import java.time.OffsetDateTime;

public record ServiceabilityResponse(
        String pincode,
        String carrierCode,
        ServiceabilityStatus status,
        boolean codAvailable,
        boolean prepaidAvailable,
        String source,
        OffsetDateTime updatedAt
) {
}
