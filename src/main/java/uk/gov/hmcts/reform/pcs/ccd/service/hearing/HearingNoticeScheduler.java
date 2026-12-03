package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
public class HearingNoticeScheduler {

    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;
    private final JacksonSerializer serializer;

    public HearingNoticeScheduler(SchedulerClient schedulerClient, FeatureToggleService featureToggleService,
                                  ObjectMapper objectMapper) {
        this.schedulerClient = schedulerClient;
        this.featureToggleService = featureToggleService;
        this.serializer = new JacksonSerializer(objectMapper);
    }

    /**
     * Schedules the notice of hearing for the hearing as it now stands. With hearing change notices off this is
     * unchanged: one job per hearing, carrying only the case and the hearing. With them on, the job records the
     * notice number it is for, so it is skipped if a later change gives the hearing a new number before it runs.
     */
    public void scheduleHearingNoticeGeneration(long caseReference, HearingEntity hearing,
                                                boolean changeNoticesEnabled) {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1B)) {
            return;
        }
        if (!changeNoticesEnabled) {
            schedulerClient.scheduleIfNotExists(noticeOfHearingTask(String.valueOf(hearing.getId()),
                HearingNoticeTaskData.builder().caseReference(caseReference).hearingId(hearing.getId()).build()));
            return;
        }
        scheduleNumberedNoticeOfHearing(HearingNoticeTaskData.builder()
            .caseReference(caseReference)
            .hearingId(hearing.getId())
            .noticeNumber(hearing.getNoticeNumber())
            .build(), hearing);
    }

    /**
     * Schedules a notice of hearing for the hearing as it now stands, sent only to the given parties: those an
     * adjournment adds to a without-notice hearing, who are told of the new listing but not the one it replaced.
     */
    public void scheduleNoticeOfHearingFor(long caseReference, HearingEntity hearing, List<UUID> recipientPartyIds) {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1B)) {
            return;
        }
        scheduleNumberedNoticeOfHearing(HearingNoticeTaskData.builder()
            .caseReference(caseReference)
            .hearingId(hearing.getId())
            .noticeNumber(hearing.getNoticeNumber())
            .recipientPartyIds(recipientPartyIds)
            .build(), hearing);
    }

    private void scheduleNumberedNoticeOfHearing(HearingNoticeTaskData taskData, HearingEntity hearing) {
        SchedulableInstance<HearingNoticeTaskData> instance =
            noticeOfHearingTask(String.valueOf(hearing.getId()), taskData);
        if (!schedulerClient.scheduleIfNotExists(instance) && !refreshPendingTask(instance)) {
            // The hearing's job is already running. If it is for an earlier notice number it will be skipped as
            // stale, so this notice gets a job of its own that runs once it is picked up.
            schedulerClient.scheduleIfNotExists(
                noticeOfHearingTask(followUpTaskId(hearing.getId(), hearing.getNoticeNumber()), taskData));
        }
    }

    private static SchedulableInstance<HearingNoticeTaskData> noticeOfHearingTask(String id,
                                                                                HearingNoticeTaskData data) {
        return HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR
            .instance(id)
            .data(data)
            .scheduledTo(Instant.now());
    }

    /**
     * Points a job still waiting for an earlier version of the hearing at this version. Returns false only when
     * the existing job is already running for a different notice number, so a follow-up job is needed.
     */
    private boolean refreshPendingTask(SchedulableInstance<HearingNoticeTaskData> instance) {
        try {
            Optional<ScheduledExecution<Object>> existing = schedulerClient.getScheduledExecution(instance);
            if (existing.isEmpty()) {
                // It finished between the two calls, so the job can be scheduled again as normal.
                return schedulerClient.scheduleIfNotExists(instance);
            }
            if (!existing.get().isPicked()) {
                schedulerClient.reschedule(instance);
                return true;
            }
            // One running for this same number reads the hearing as it now is, as it did before change notices.
            Integer noticeNumber = instance.getTaskInstance().getData().getNoticeNumber();
            return Objects.equals(noticeNumberOf(existing.get()), noticeNumber);
        } catch (RuntimeException e) {
            log.warn("Could not update the pending notice of hearing task {}", instance.getId(), e);
            return false;
        }
    }

    private Integer noticeNumberOf(ScheduledExecution<Object> execution) {
        return serializer.deserialize(HearingNoticeTaskData.class, execution.getRawData()).getNoticeNumber();
    }

    static String followUpTaskId(Integer hearingId, Integer noticeNumber) {
        return "%d-%d".formatted(hearingId, noticeNumber);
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

    /**
     * Whether a hearing change notice for this notice number is still waiting or being generated. An edit made
     * meanwhile must take the next number, so the change notice, which describes the listing before the edit, is
     * not filed or posted.
     */
    public boolean isChangeNoticeOutstanding(Integer hearingId, Integer noticeNumber) {
        if (hearingId == null || noticeNumber == null) {
            return false;
        }
        try {
            return schedulerClient.getScheduledExecution(TaskInstanceId.of(
                HearingNoticeGenerationComponent.HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName(),
                changeNoticeTaskId(hearingId, noticeNumber))).isPresent();
        } catch (RuntimeException e) {
            // Taking a new number only ever skips a notice for an out-of-date listing.
            log.warn("Could not check for a pending hearing change notice for hearing {}", hearingId, e);
            return true;
        }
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
