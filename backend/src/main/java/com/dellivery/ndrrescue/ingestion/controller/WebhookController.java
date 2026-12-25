package com.dellivery.ndrrescue.ingestion.controller;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import com.dellivery.ndrrescue.ingestion.service.NdrWebhookService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final NdrWebhookService ndrWebhookService;

    public WebhookController(NdrWebhookService ndrWebhookService) {
        this.ndrWebhookService = ndrWebhookService;
    }

    @PostMapping("/ndr/{secret}")
    public ResponseEntity<Void> receiveNdr(@Valid @RequestBody TmsNdrDto request) {
        ndrWebhookService.process(request);
        return ResponseEntity.accepted().build();
    }
}
