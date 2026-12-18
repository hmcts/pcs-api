package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;

import java.time.Duration;

/**
 * Deletes the scans that were uploaded but never made a case. Their documents are left in CDAM, which expires a
 * document that is attached to no case.
 */
@Slf4j
@Component
public class PaperScanCleanupScheduledTask {

    private static final String PAPER_SCAN_CLEANUP_TASK = "paper-scan-cleanup-task";

    private final String schedule;
    private final Duration discardAfter;
    private final int maxRetries;
    private final Duration backoffDelay;
    private final PaperScanService paperScanService;

    public PaperScanCleanupScheduledTask(
        @Value("${paper-scan-cleanup.schedule}") String schedule,
        @Value("${paper-scan-cleanup.discard-after-hours}") int discardAfterHours,
        @Value("${paper-scan-cleanup.request.max-retries:3}") int maxRetries,
        @Value("${paper-scan-cleanup.request.backoff-delay-seconds:10s}") Duration backoffDelay,
        PaperScanService paperScanService) {
        this.schedule = schedule;
        this.discardAfter = Duration.ofHours(discardAfterHours);
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
        this.paperScanService = paperScanService;
    }

    @Bean
    public RecurringTask<Void> paperScanCleanupTask() {
        return Tasks.recurring(PAPER_SCAN_CLEANUP_TASK, Schedules.parseSchedule(schedule))
            .onFailure(FailureHandler.<Void>maxRetries(maxRetries)
                           .withBackoff(backoffDelay)
                           .then((executionComplete, executionOperations) -> executionOperations.stop()))
            .execute((taskInstance, executionContext) -> runSweep());
    }

    public void runSweep() {
        int deleted = paperScanService.deleteUnusedOlderThan(discardAfter);
        log.info("Deleted {} paper scans that never made a case", deleted);
    }
}
