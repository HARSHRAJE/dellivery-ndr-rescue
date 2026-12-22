package com.dellivery.ndrrescue.ingestion.dto;

import tools.jackson.databind.JsonNode;

public record TmsItemDto(
        String sku,
        String name,
        JsonNode qty
) {}
