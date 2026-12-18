package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Schedules the reading of an uploaded scan.
 */
@Component
public class ScanExtractionScheduler {

    private final SchedulerClient schedulerClient;
    private final Clock utcClock;
    private final Duration initialDelay;

    public ScanExtractionScheduler(SchedulerClient schedulerClient,
                                   Clock utcClock,
                                   @Value("${document-intelligence.extraction.initial-delay}") Duration initialDelay) {
        this.schedulerClient = schedulerClient;
        this.utcClock = utcClock;
        this.initialDelay = initialDelay;
    }

    public void schedule(UUID scanId) {
        String reference = scanId.toString();
        schedulerClient.scheduleIfNotExists(
            ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR
                .instance(reference)
                .data(ScanExtractionTaskData.builder().scanId(reference).build())
                .scheduledTo(Instant.now(utcClock).plus(initialDelay))
        );
    }
}
