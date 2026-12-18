package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService.Progress;

import java.time.Duration;
import java.util.UUID;

/**
 * Runs {@link ScanExtractionService} for a scan. Each run does one step and, while Document Intelligence is still
 * reading, reschedules itself after the poll interval. A run that fails is retried with exponential backoff, and
 * once the retries are spent the failure is recorded on the scan so the caseworker can carry on by hand.
 */
@Slf4j
@Component
public class ScanExtractionTaskComponent {

    private static final String SCAN_EXTRACTION_TASK_NAME = "paper-scan-extraction-task";

    public static final TaskDescriptor<ScanExtractionTaskData> SCAN_EXTRACTION_TASK_DESCRIPTOR =
        TaskDescriptor.of(SCAN_EXTRACTION_TASK_NAME, ScanExtractionTaskData.class);

    private final ScanExtractionService scanExtractionService;
    private final int maxRetries;
    private final Duration backoffDelay;
    private final Duration pollInterval;

    public ScanExtractionTaskComponent(
        ScanExtractionService scanExtractionService,
        @Value("${document-intelligence.extraction.max-retries}") int maxRetries,
        @Value("${document-intelligence.extraction.backoff-delay}") Duration backoffDelay,
        @Value("${document-intelligence.extraction.poll-interval}") Duration pollInterval
    ) {
        this.scanExtractionService = scanExtractionService;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
        this.pollInterval = pollInterval;
    }

    @Bean
    public CustomTask<ScanExtractionTaskData> scanExtractionTask() {
        return Tasks.custom(SCAN_EXTRACTION_TASK_DESCRIPTOR)
            .onFailure(new FailureHandler.MaxRetriesFailureHandler<>(
                maxRetries,
                new FailureHandler.ExponentialBackoffFailureHandler<>(backoffDelay)
            ))
            .execute((taskInstance, executionContext) -> {
                ScanExtractionTaskData taskData = taskInstance.getData();
                UUID scanId = UUID.fromString(taskData.getScanId());

                try {
                    Progress progress = scanExtractionService.advance(scanId);
                    if (progress == Progress.COMPLETE) {
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    return new CompletionHandler.OnCompleteReschedule<>(Schedules.fixedDelay(pollInterval), taskData);
                } catch (Exception e) {
                    if (e instanceof ScanNotFoundException) {
                        log.info("Paper scan {} no longer exists, so its extraction stops", scanId);
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    if (isLostRace(e) && scanExtractionService.extractionFinished(scanId)) {
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    int attempt = executionContext.getExecution().consecutiveFailures + 1;
                    if (isPermanent(e) || attempt > maxRetries) {
                        log.error("Reading paper scan {} failed permanently after {} attempt(s)",
                                  scanId, attempt, e);
                        recordFailureWithoutFailingTheTask(scanId, describe(e));
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    log.warn("Reading paper scan {} failed on attempt {}/{}: {}",
                             scanId, attempt, maxRetries + 1, e.getMessage());
                    throw e;
                }
            });
    }

    // A problem recording the failure is logged rather than thrown into the retry handler, as a scan that failed to be
    // read can still be answered by hand.
    private void recordFailureWithoutFailingTheTask(UUID scanId, String reason) {
        try {
            scanExtractionService.completeWithFailure(scanId, reason);
        } catch (ScanNotFoundException e) {
            log.info("Paper scan {} no longer exists, so its failure is not recorded", scanId);
        } catch (RuntimeException e) {
            log.error("Could not record the failure of paper scan {}", scanId, e);
        }
    }

    private static boolean isLostRace(Exception e) {
        return e instanceof OptimisticLockingFailureException;
    }

    private static boolean isPermanent(Exception e) {
        return e instanceof DocumentIntelligenceException failure && !failure.isRetryable();
    }

    private static String describe(Exception e) {
        return e instanceof DocumentIntelligenceException ? e.getMessage()
            : "The scan could not be processed (" + e.getClass().getSimpleName() + ")";
    }
}
