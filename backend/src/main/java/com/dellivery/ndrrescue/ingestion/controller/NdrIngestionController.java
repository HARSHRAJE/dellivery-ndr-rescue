package com.dellivery.ndrrescue.ingestion.controller;

import com.dellivery.ndrrescue.ingestion.dto.NdrIngestionResponse;
import com.dellivery.ndrrescue.ingestion.service.NdrIngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ingestion")
public class NdrIngestionController {

    private final NdrIngestionService ndrIngestionService;

    public NdrIngestionController(NdrIngestionService ndrIngestionService) {
        this.ndrIngestionService = ndrIngestionService;
    }

    @PostMapping("/ndr")
    public ResponseEntity<NdrIngestionResponse> ingestNdrs() {
        return ResponseEntity.ok(ndrIngestionService.ingest());
    }
}
