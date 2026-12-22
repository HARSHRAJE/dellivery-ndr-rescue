package com.dellivery.ndrrescue.ingestion.dto;

public record NdrIngestionResponse(
        String status,
        int pagesFetched,
        int recordsFetched,
        int shipmentsInserted,
        int shipmentsUpdated,
        int ndrInserted,
        int ndrUpdated,
        int failed
) {}
