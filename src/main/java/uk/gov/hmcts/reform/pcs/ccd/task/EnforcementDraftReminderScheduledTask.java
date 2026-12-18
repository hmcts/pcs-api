package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDraftReminderService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;

import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;

/**
 * Emails claimants whose draft enforcement application will soon be deleted by
 * {@link EnforcementDraftDeletionScheduledTask}.
 */
@Slf4j
@Component
public class EnforcementDraftReminderScheduledTask {

    private static final String ENFORCEMENT_DRAFT_REMINDER_TASK = "enforcement-draft-reminder-task";

    private final String schedule;
    private final int discardAfterDays;
    private final int remindDaysBeforeDeletion;
    private final int maxRetries;
    private final Duration backoffDelay;

    private final EnforcementDraftReminderService enforcementDraftReminderService;
    private final FeatureToggleService featureToggleService;

    public EnforcementDraftReminderScheduledTask(
            @Value("${enforcement-draft-reminder.schedule}") String schedule,
            @Value("${enforcement-draft-deletion.discard-after-days}") int discardAfterDays,
            @Value("${enforcement-draft-reminder.remind-days-before-deletion}") int remindDaysBeforeDeletion,
            @Value("${enforcement-draft-reminder.request.max-retries:3}") int maxRetries,
            @Value("${enforcement-draft-reminder.request.backoff-delay-seconds:10s}") Duration backoffDelay,
            EnforcementDraftReminderService enforcementDraftReminderService,
            FeatureToggleService featureToggleService) {
        if (remindDaysBeforeDeletion <= 0 || remindDaysBeforeDeletion >= discardAfterDays) {
            throw new IllegalArgumentException(
                    "enforcement-draft-reminder.remind-days-before-deletion must be between 1 and "
                            + (discardAfterDays - 1) + " but was " + remindDaysBeforeDeletion);
        }
        this.schedule = schedule;
        this.discardAfterDays = discardAfterDays;
        this.remindDaysBeforeDeletion = remindDaysBeforeDeletion;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
        this.enforcementDraftReminderService = enforcementDraftReminderService;
        this.featureToggleService = featureToggleService;
    }

    @Bean
    public RecurringTask<Void> enforcementDraftReminderTask() {
        return Tasks.recurring(ENFORCEMENT_DRAFT_REMINDER_TASK, Schedules.parseSchedule(schedule))
                .onFailure(FailureHandler.<Void>maxRetries(maxRetries)
                        .withBackoff(backoffDelay)
                        .then((executionComplete, executionOperations)
                                -> executionOperations.stop()))
                .execute((taskInstance, executionContext) -> runSweep());
    }

    public void runSweep() {
        if (featureToggleService.isEnabled(ENFORCEMENT)) {
            log.info("runSweep starting up for Enforcement draft reminders ...");
            enforcementDraftReminderService.sendDraftRemindersBatch(discardAfterDays, remindDaysBeforeDeletion);
            log.info("--- runSweep closing down for Enforcement draft reminders");
        } else {
            log.info("Enforcement draft reminders Not enabled in this release.");
        }
    }
}
