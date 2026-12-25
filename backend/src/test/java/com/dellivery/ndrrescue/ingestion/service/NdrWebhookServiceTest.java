package com.dellivery.ndrrescue.ingestion.service;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

class NdrWebhookServiceTest {

    @Test
    void retriesAnIdempotentUpsertConflictBeforeSchedulingChatProvisioning() {
        NdrRecordUpsertService upsertService = mock(NdrRecordUpsertService.class);
        NdrWebhookWorkflowService workflowService = mock(NdrWebhookWorkflowService.class);
        NdrWebhookService service = new NdrWebhookService(upsertService, workflowService);
        TmsNdrDto request = new TmsNdrDto(
                "ndr-123",
                "awb-123",
                null,
                "CUSTOMER_UNAVAILABLE",
                null,
                1,
                null,
                "COD",
                null,
                null,
                null,
                List.of()
        );
        doThrow(new DataIntegrityViolationException("duplicate NDR delivery"))
                .doReturn(new NdrRecordUpsertService.UpsertResult(false, false))
                .when(upsertService)
                .upsert(request);

        service.process(request);

        InOrder processingOrder = inOrder(upsertService, workflowService);
        processingOrder.verify(upsertService, times(2)).upsert(request);
        processingOrder.verify(workflowService).provisionCustomerChat("ndr-123");
    }
}
