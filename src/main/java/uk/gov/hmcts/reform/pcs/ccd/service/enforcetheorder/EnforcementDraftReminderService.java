package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Emails the claimant when their draft enforcement application is due to be deleted soon (HDPI-2544).
 */
@Slf4j
@Service
public class EnforcementDraftReminderService {

    /**
     * Sends a reminder for every draft enforcement application that will be deleted within
     * {@code remindDaysBeforeDeletion} days and has not already been reminded since it was last saved.
     *
     * @param discardAfterDays how long a draft is kept before the deletion job removes it
     * @param remindDaysBeforeDeletion how many days before deletion the reminder is sent
     */
    public void sendDraftRemindersBatch(int discardAfterDays, int remindDaysBeforeDeletion) {
        // TODO HDPI-2544: find due drafts and send reminders once the BA questions on the deletion date,
        //  recipient, warrant/writ fallback and Welsh are answered.
        log.info("Enforcement draft reminders: drafts are deleted after {} days, reminders go {} days before",
                 discardAfterDays, remindDaysBeforeDeletion);
    }
}
