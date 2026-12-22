package com.dellivery.ndrrescue.tms.dto;

import tools.jackson.databind.JsonNode;

public record NdrPageResponse(
        JsonNode data,
        JsonNode nextPage
) {}
