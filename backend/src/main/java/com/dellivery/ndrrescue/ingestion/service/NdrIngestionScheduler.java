package com.dellivery.ndrrescue.ingestion.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "ingestion.polling-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class NdrIngestionScheduler {

    private static final Logger logger = LoggerFactory.getLogger(NdrIngestionScheduler.class);

    private final NdrIngestionService ingestionService;

    public NdrIngestionScheduler(NdrIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Scheduled(
            fixedDelayString = "${ingestion.poll-interval-ms:300000}",
            initialDelayString = "${ingestion.initial-delay-ms:10000}"
    )
    public void syncOpenNdrs() {
        var result = ingestionService.ingest();
        if (result.failed() == 0) {
            logger.info(
                    "TMS NDR sync completed: pages={}, records={}, inserted={}, updated={}",
                    result.pagesFetched(),
                    result.recordsFetched(),
                    result.ndrInserted(),
                    result.ndrUpdated()
            );
        } else {
            logger.warn(
                    "TMS NDR sync completed with invalid records: pages={}, records={}, inserted={}, updated={}, failed={}",
                    result.pagesFetched(),
                    result.recordsFetched(),
                    result.ndrInserted(),
                    result.ndrUpdated(),
                    result.failed()
            );
        }
    }
}
