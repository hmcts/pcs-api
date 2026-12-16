package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimDraftDiscardService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;

/**
 * Recurring task that discards counterclaims still awaiting payment a configurable number of days
 * (90 by default) after the defendant response was submitted.
 */
@Slf4j
@Component
public class CounterClaimDraftDeletionScheduledTask {

    private static final String COUNTERCLAIM_DRAFT_DELETION_TASK = "counterclaim-draft-deletion-task";

    private final String schedule;
    private final int discardAfterDays;
    private final int maxRetries;
    private final Duration backoffDelay;

    private final CounterClaimDraftDiscardService counterClaimDraftDiscardService;
    private final FeatureToggleService featureToggleService;

    public CounterClaimDraftDeletionScheduledTask(
            @Value("${counterclaim-draft-deletion.schedule}") String schedule,
            @Value("${counterclaim-draft-deletion.discard-after-days}") int discardAfterDays,
            @Value("${counterclaim-draft-deletion.request.max-retries:3}") int maxRetries,
            @Value("${counterclaim-draft-deletion.request.backoff-delay-seconds:10s}") Duration backoffDelay,
            CounterClaimDraftDiscardService counterClaimDraftDiscardService,
            FeatureToggleService featureToggleService) {
        this.schedule = schedule;
        this.discardAfterDays = discardAfterDays;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
        this.counterClaimDraftDiscardService = counterClaimDraftDiscardService;
        this.featureToggleService = featureToggleService;
    }

    @Bean
    public RecurringTask<Void> counterClaimDraftDeletionTask() {
        return Tasks.recurring(COUNTERCLAIM_DRAFT_DELETION_TASK, Schedules.parseSchedule(schedule))
            .onFailure(FailureHandler.<Void>maxRetries(maxRetries)
                   .withBackoff(backoffDelay)
                   .then((executionComplete, executionOperations)
                             -> executionOperations.stop()))
            .execute((taskInstance, executionContext) -> runSweep());
    }

    public void runSweep() {
        if (featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            log.info("Counterclaim draft deletion starting, discarding unpaid counterclaims after {} days",
                     discardAfterDays);
            counterClaimDraftDiscardService.discardUnpaidCounterClaims(discardAfterDays);
            log.info("Counterclaim draft deletion finished");
        } else {
            log.info("Counterclaim draft deletion not enabled in this release.");
        }
    }
}
