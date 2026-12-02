package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskInstanceId;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.task.HearingNoticeGenerationComponent;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;

@Slf4j
@Component
public class HearingNoticeScheduler {

    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;

    public HearingNoticeScheduler(SchedulerClient schedulerClient, FeatureToggleService featureToggleService) {
        this.schedulerClient = schedulerClient;
        this.featureToggleService = featureToggleService;
    }

    /**
     * Schedules the notice of hearing for the hearing as it now stands. The task records the notice number it is
     * for, so it is skipped if a later change gives the hearing a new number before it runs.
     */
    public void scheduleHearingNoticeGeneration(long caseReference, HearingEntity hearing) {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1B)) {
            return;
        }
        HearingNoticeTaskData taskData = HearingNoticeTaskData.builder()
            .caseReference(caseReference)
            .hearingId(hearing.getId())
            .noticeNumber(hearing.getNoticeNumber())
            .build();

        SchedulableInstance<HearingNoticeTaskData> instance =
            HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR
            .instance(String.valueOf(hearing.getId()))
            .data(taskData)
            .scheduledTo(Instant.now());
        if (!schedulerClient.scheduleIfNotExists(instance)) {
            // A notice still waiting for an earlier version of the hearing now generates this version's notice.
            refreshPendingTask(instance);
        }
    }

    private void refreshPendingTask(SchedulableInstance<HearingNoticeTaskData> instance) {
        try {
            if (schedulerClient.getScheduledExecution(instance)
                .filter(execution -> !execution.isPicked()).isPresent()) {
                schedulerClient.reschedule(instance);
            }
        } catch (RuntimeException e) {
            log.warn("Could not update the pending notice of hearing task {}", instance.getId(), e);
        }
    }

    /**
     * Schedules a hearing change notice under its own task, identified by the hearing and the notice number it was
     * issued under, so it never merges with the hearing's notice of hearing or another change. A notice of hearing
     * still waiting to be generated for the hearing is withdrawn, as it describes a listing that no longer stands.
     */
    public void scheduleHearingChangeNotice(long caseReference, HearingChangeNotice notice) {
        Integer hearingId = notice.hearingId();
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1B)) {
            return;
        }
        withdrawPendingNoticeOfHearing(hearingId);
        HearingNoticeTaskData taskData = HearingNoticeTaskData.builder()
            .caseReference(caseReference)
            .hearingId(hearingId)
            .change(notice.change())
            .noticeNumber(notice.noticeNumber())
            .originalHearingDate(notice.originalHearingDate())
            .recipientPartyIds(notice.recipientPartyIds())
            .build();

        schedulerClient.scheduleIfNotExists(
            HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR
                .instance(changeNoticeTaskId(hearingId, notice.noticeNumber()))
                .data(taskData)
                .scheduledTo(Instant.now())
        );
    }

    static String changeNoticeTaskId(Integer hearingId, Integer noticeNumber) {
        return "change-%d-%d".formatted(hearingId, noticeNumber);
    }

    // One already running is left to finish: its notice is filed under the old notice number, which is never posted.
    private void withdrawPendingNoticeOfHearing(Integer hearingId) {
        TaskInstanceId pending = TaskInstanceId.of(
            HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName(), String.valueOf(hearingId));
        try {
            if (schedulerClient.getScheduledExecution(pending).filter(execution -> !execution.isPicked()).isPresent()) {
                schedulerClient.cancel(pending);
            }
        } catch (RuntimeException e) {
            log.warn("Could not withdraw the pending notice of hearing for hearing {}", hearingId, e);
        }
    }
}
