package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatusSyncService;

/**
 * Recurring db-scheduler task that brings each sent letter's print status over from Send Letter. Cadence
 * is set by {@code LETTER_STATUS_SYNC_SCHEDULE}.
 */
@Component
public class LetterStatusSyncScheduledTask {

    public static final String LETTER_STATUS_SYNC_TASK_NAME = "letter-status-sync-task";

    private final LetterStatusSyncService letterStatusSyncService;
    private final String schedule;

    public LetterStatusSyncScheduledTask(LetterStatusSyncService letterStatusSyncService,
                                         @Value("${bulk-print.status-sync.schedule}") String schedule) {
        this.letterStatusSyncService = letterStatusSyncService;
        this.schedule = schedule;
    }

    @Bean
    public RecurringTask<Void> letterStatusSyncTask() {
        return Tasks.recurring(LETTER_STATUS_SYNC_TASK_NAME, Schedules.parseSchedule(schedule))
            .execute((taskInstance, executionContext) -> runSync());
    }

    void runSync() {
        letterStatusSyncService.syncLetters();
    }
}
