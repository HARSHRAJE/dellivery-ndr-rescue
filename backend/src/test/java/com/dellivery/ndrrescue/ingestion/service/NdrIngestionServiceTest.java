package com.dellivery.ndrrescue.ingestion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import com.dellivery.ndrrescue.ingestion.dto.NdrIngestionResponse;
import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import com.dellivery.ndrrescue.ingestion.dto.TmsNdrPage;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class NdrIngestionServiceTest {

    @Test
    void processesPagesSequentiallyAndCountsUpserts() {
        TmsClient tmsClient = mock(TmsClient.class);
        NdrRecordUpsertService upsertService = mock(NdrRecordUpsertService.class);
        CustomerChatProvisioningService provisioningService =
                mock(CustomerChatProvisioningService.class);

        TmsNdrDto record = new TmsNdrDto(
                "ndr-1",
                "awb-1",
                "brand",
                "CUSTOMER_NOT_REACHABLE",
                "remark",
                1,
                null,
                "COD",
                null,
                null,
                null,
                List.of()
        );
        when(tmsClient.getNdrsPage(1, 50))
                .thenReturn(new TmsNdrPage(List.of(record), 1, 50, 2, 2));
        when(tmsClient.getNdrsPage(2, 50))
                .thenReturn(new TmsNdrPage(List.of(record), 2, 50, 2, null));
        when(upsertService.upsert(record))
                .thenReturn(new NdrRecordUpsertService.UpsertResult(true, true))
                .thenReturn(new NdrRecordUpsertService.UpsertResult(false, false));

        NdrIngestionService service = new NdrIngestionService(
                tmsClient,
                upsertService,
                provisioningService
        );

        NdrIngestionResponse response = service.ingest();

        InOrder pageOrder = inOrder(tmsClient);
        pageOrder.verify(tmsClient).getNdrsPage(1, 50);
        pageOrder.verify(tmsClient).getNdrsPage(2, 50);
        verify(upsertService, org.mockito.Mockito.times(2)).upsert(record);
        verify(provisioningService, org.mockito.Mockito.times(2))
                .provisionForNdr("ndr-1");
        assertEquals("COMPLETED", response.status());
        assertEquals(2, response.pagesFetched());
        assertEquals(2, response.recordsFetched());
        assertEquals(1, response.shipmentsInserted());
        assertEquals(1, response.shipmentsUpdated());
        assertEquals(1, response.ndrInserted());
        assertEquals(1, response.ndrUpdated());
        assertEquals(0, response.failed());
    }

    @Test
    void countsInvalidRecordsAndContinues() {
        TmsClient tmsClient = mock(TmsClient.class);
        NdrRecordUpsertService upsertService = mock(NdrRecordUpsertService.class);
        CustomerChatProvisioningService provisioningService =
                mock(CustomerChatProvisioningService.class);
        TmsNdrDto invalidRecord = new TmsNdrDto(
                null, " ", null, null, null, null, null, null, null, null, null, null
        );
        TmsNdrDto validRecord = new TmsNdrDto(
                "ndr-1", "awb-1", null, null, null, null, null, null, null, null, null, null
        );
        when(tmsClient.getNdrsPage(1, 50))
                .thenReturn(new TmsNdrPage(Arrays.asList(invalidRecord, validRecord), 1, 50, 2, null));
        when(upsertService.upsert(invalidRecord))
                .thenThrow(new InvalidNdrRecordException("NDR ID and AWB are required"));
        when(upsertService.upsert(validRecord))
                .thenReturn(new NdrRecordUpsertService.UpsertResult(true, true));

        NdrIngestionService service = new NdrIngestionService(
                tmsClient,
                upsertService,
                provisioningService
        );

        NdrIngestionResponse response = service.ingest();

        assertEquals("COMPLETED_WITH_ERRORS", response.status());
        assertEquals(2, response.recordsFetched());
        assertEquals(1, response.failed());
        assertEquals(1, response.shipmentsInserted());
        assertEquals(1, response.ndrInserted());
        verify(provisioningService).provisionForNdr("ndr-1");
    }

    @Test
    void propagatesUnexpectedUpsertFailures() {
        TmsClient tmsClient = mock(TmsClient.class);
        NdrRecordUpsertService upsertService = mock(NdrRecordUpsertService.class);
        CustomerChatProvisioningService provisioningService =
                mock(CustomerChatProvisioningService.class);
        TmsNdrDto record = new TmsNdrDto(
                "ndr-1", "awb-1", null, null, null, null, null, null, null, null, null, null
        );
        when(tmsClient.getNdrsPage(1, 50))
                .thenReturn(new TmsNdrPage(List.of(record), 1, 50, 1, null));
        when(upsertService.upsert(record))
                .thenThrow(new IllegalStateException("database failure"));

        NdrIngestionService service = new NdrIngestionService(
                tmsClient,
                upsertService,
                provisioningService
        );

        assertThrows(IllegalStateException.class, service::ingest);
    }
}
