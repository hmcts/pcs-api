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
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService.Progress;

import java.time.Duration;

/**
 * Runs {@link ScanExtractionService} for a case. Each run does one step and, while Document Intelligence is still
 * reading, reschedules itself after the poll interval. A run that fails is retried with exponential backoff, and
 * once the retries are spent the failure is recorded on the case so the caseworker can carry on by hand.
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
                long caseReference = Long.parseLong(taskData.getCaseReference());

                try {
                    Progress progress = scanExtractionService.advance(caseReference, taskData.getPollCount());
                    if (progress == Progress.COMPLETE) {
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    return new CompletionHandler.OnCompleteReschedule<>(
                        Schedules.fixedDelay(pollInterval),
                        ScanExtractionTaskData.builder()
                            .caseReference(taskData.getCaseReference())
                            .pollCount(taskData.getPollCount() + 1)
                            .build());
                } catch (Exception e) {
                    if (e instanceof CaseNotFoundException) {
                        log.info("Case {} no longer exists, so its scan extraction stops", caseReference);
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    if (isLostRace(e) && scanExtractionService.extractionFinished(caseReference)) {
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    int attempt = executionContext.getExecution().consecutiveFailures + 1;
                    if (isPermanent(e) || attempt > maxRetries) {
                        log.error("Reading the scan for case {} failed permanently after {} attempt(s)",
                                  caseReference, attempt, e);
                        recordFailureWithoutFailingTheTask(caseReference, describe(e));
                        return new CompletionHandler.OnCompleteRemove<>();
                    }
                    log.warn("Reading the scan for case {} failed on attempt {}/{}: {}",
                             caseReference, attempt, maxRetries + 1, e.getMessage());
                    throw e;
                }
            });
    }

    // The failure is saved before the case is moved on, and a case that cannot be moved on can still be reviewed by
    // hand, so a problem here is logged rather than thrown into the retry handler.
    private void recordFailureWithoutFailingTheTask(long caseReference, String reason) {
        try {
            scanExtractionService.completeWithFailure(caseReference, reason);
        } catch (CaseNotFoundException e) {
            log.info("Case {} no longer exists, so its scan failure is not recorded", caseReference);
        } catch (RuntimeException e) {
            log.error("Could not move case {} to scan review after the scan failed", caseReference, e);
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
