package com.dellivery.ndrrescue.ingestion.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.JsonNode;

public record TmsNdrDto(
        @JsonProperty("ndr_id") String ndrId,
        String awb,
        String brand,
        @JsonProperty("reason_code") String reasonCode,
        @JsonProperty("courier_remark") String courierRemark,
        @JsonProperty("attempt_no") Integer attemptNo,
        @JsonProperty("attempted_at") JsonNode attemptedAt,
        @JsonProperty("payment_mode") String paymentMode,
        @JsonProperty("cod_amount") JsonNode codAmount,
        TmsCustomerDto customer,
        TmsAddressDto address,
        List<TmsItemDto> items
) {}
