package com.dellivery.ndrrescue.ingestion.service;

import com.dellivery.ndrrescue.ingestion.dto.NdrIngestionResponse;
import com.dellivery.ndrrescue.ingestion.dto.TmsNdrPage;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import org.springframework.stereotype.Service;

@Service
public class NdrIngestionService {

    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGES = 10_000;
    private static final long PAGE_DELAY_MILLIS = 2_100;

    private final TmsClient tmsClient;
    private final NdrRecordUpsertService upsertService;
    private final CustomerChatProvisioningService customerChatProvisioningService;

    public NdrIngestionService(
            TmsClient tmsClient,
            NdrRecordUpsertService upsertService,
            CustomerChatProvisioningService customerChatProvisioningService
    ) {
        this.tmsClient = tmsClient;
        this.upsertService = upsertService;
        this.customerChatProvisioningService = customerChatProvisioningService;
    }

    public synchronized NdrIngestionResponse ingest() {
        int pageNumber = 1;
        int pagesFetched = 0;
        int recordsFetched = 0;
        int shipmentsInserted = 0;
        int shipmentsUpdated = 0;
        int ndrInserted = 0;
        int ndrUpdated = 0;
        int failed = 0;

        while (pageNumber != 0 && pagesFetched < MAX_PAGES) {
            if (pagesFetched > 0) {
                waitForRateLimit();
            }

            TmsNdrPage page = tmsClient.getNdrsPage(pageNumber, PAGE_SIZE);
            if (page == null || page.data() == null) {
                throw new IllegalStateException(
                        "TMS returned an invalid NDR page: " + pageNumber
                );
            }

            pagesFetched++;
            recordsFetched += page.data().size();

            for (var ndr : page.data()) {
                try {
                    NdrRecordUpsertService.UpsertResult result = upsertService.upsert(ndr);
                    if (result.shipmentInserted()) {
                        shipmentsInserted++;
                    } else {
                        shipmentsUpdated++;
                    }
                    if (result.ndrInserted()) {
                        ndrInserted++;
                    } else {
                        ndrUpdated++;
                    }
                    customerChatProvisioningService.provisionForNdr(ndr.ndrId());
                } catch (InvalidNdrRecordException exception) {
                    failed++;
                }
            }

            Integer nextPage = page.nextPage();
            if (nextPage == null) {
                pageNumber = 0;
            } else {
                if (nextPage <= pageNumber) {
                    throw new IllegalStateException(
                            "TMS returned invalid next_page: " + nextPage
                    );
                }
                pageNumber = nextPage;
            }
        }

        if (pagesFetched >= MAX_PAGES && pageNumber != 0) {
            throw new IllegalStateException("Maximum ingestion page limit reached");
        }

        return new NdrIngestionResponse(
                failed == 0 ? "COMPLETED" : "COMPLETED_WITH_ERRORS",
                pagesFetched,
                recordsFetched,
                shipmentsInserted,
                shipmentsUpdated,
                ndrInserted,
                ndrUpdated,
                failed
        );
    }

    private void waitForRateLimit() {
        try {
            Thread.sleep(PAGE_DELAY_MILLIS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("NDR ingestion interrupted", exception);
        }
    }
}
