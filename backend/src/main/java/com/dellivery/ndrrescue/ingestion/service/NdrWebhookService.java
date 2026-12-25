package com.dellivery.ndrrescue.ingestion.service;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class NdrWebhookService {

    private final NdrRecordUpsertService upsertService;
    private final NdrWebhookWorkflowService workflowService;

    public NdrWebhookService(
            NdrRecordUpsertService upsertService,
            NdrWebhookWorkflowService workflowService
    ) {
        this.upsertService = upsertService;
        this.workflowService = workflowService;
    }

    public void process(TmsNdrDto request) {
        try {
            upsertService.upsert(request);
        } catch (DataIntegrityViolationException duplicateRace) {
            upsertService.upsert(request);
        }
        workflowService.provisionCustomerChat(request.ndrId());
    }
}
