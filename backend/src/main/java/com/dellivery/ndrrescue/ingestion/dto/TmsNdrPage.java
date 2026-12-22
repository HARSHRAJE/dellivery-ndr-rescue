package com.dellivery.ndrrescue.ingestion.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

public record TmsNdrPage(
        List<TmsNdrDto> data,
        int page,
        @JsonProperty("per_page") int perPage,
        int total,
        @JsonProperty("next_page") Integer nextPage
) {}
