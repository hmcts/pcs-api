package uk.gov.hmcts.reform.pcs.hearings.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskInstanceId;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@Slf4j
@Component
public class HmcHearingNoticeScheduler {

    static final String URGENT_PRIORITY = "Urgent";
    static final String STANDARD_PRIORITY = "Standard";

    private final SchedulerClient schedulerClient;
    private final JacksonSerializer serializer;
    private final FeatureToggleService featureToggleService;
    private final Clock ukClock;
    private final LocalTime standardSendTime;

    public HmcHearingNoticeScheduler(SchedulerClient schedulerClient,
                                     ObjectMapper objectMapper,
                                     FeatureToggleService featureToggleService,
                                     @Qualifier("ukClock") Clock ukClock,
                                     @Value("${hmc-hearing-notice.standard-send-time}") String standardSendTime) {
        this.schedulerClient = schedulerClient;
        this.serializer = new JacksonSerializer(objectMapper);
        this.featureToggleService = featureToggleService;
        this.ukClock = ukClock;
        this.standardSendTime = LocalTime.parse(standardSendTime);
    }

    /**
     * Schedules the hearing notice task, unless HMC integration is off. An urgent hearing's task is due straight away,
     * a standard one's at the next standard send time (UK time), to fit the Xerox print run. Any other priority,
     * including none, is logged as a warning and due straight away. The task ID is the HMC hearing ID and request
     * version. List Assist can relist a hearing, for example on a new date, without a new request version, so when
     * that task is still waiting for a listing HMC received at a different time, it is given the new listing and due
     * time instead. A repeated message for the same listing leaves the task as it is. A task running at that moment
     * cannot be changed: the scheduler client throws, and the HMC message is delivered again later.
     */
    public void schedule(HmcHearingNoticeTaskData data) {
        if (!featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
            log.info("HMC integration is off: no hearing notice task for hearing {} on case {}",
                     data.getHmcHearingId(), data.getCaseReference());
            return;
        }

        String priority = data.getHearingPriority();
        if (!URGENT_PRIORITY.equals(priority) && !STANDARD_PRIORITY.equals(priority)) {
            log.warn("Hearing {} on case {} has hearing priority {}, not {} or {}: scheduling its notice task now",
                     data.getHmcHearingId(), data.getCaseReference(), priority, URGENT_PRIORITY, STANDARD_PRIORITY);
        }

        String instanceId = instanceId(data);
        Instant scheduledTo = scheduledTo(priority);
        SchedulableInstance<HmcHearingNoticeTaskData> task =
            HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR
                .instance(instanceId)
                .data(data)
                .scheduledTo(scheduledTo);

        if (schedulerClient.scheduleIfNotExists(task)) {
            log.info("Created hearing notice task {} for hearing {} request version {} on case {} with priority {}, "
                         + "scheduled for {}", instanceId, data.getHmcHearingId(), data.getRequestVersion(),
                     data.getCaseReference(), priority, scheduledTo);
            return;
        }

        if (isWaitingForTheSameListing(instanceId, data)) {
            log.info("Hearing notice task {} for hearing {} on case {} is already waiting for this listing: not "
                         + "changed", instanceId, data.getHmcHearingId(), data.getCaseReference());
            return;
        }

        schedulerClient.reschedule(task);
        log.info("Updated hearing notice task {} for hearing {} request version {} on case {} with its latest "
                     + "listing, priority {}, scheduled for {}", instanceId, data.getHmcHearingId(),
                 data.getRequestVersion(), data.getCaseReference(), priority, scheduledTo);
    }

    // The client knows no tasks, so it hands back the waiting task's data still serialized. A task with no received
    // time was scheduled before it was stored, so it is treated as another listing.
    private boolean isWaitingForTheSameListing(String instanceId, HmcHearingNoticeTaskData data) {
        return schedulerClient.getScheduledExecution(
                TaskInstanceId.of(HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName(),
                                  instanceId))
            .map(waiting -> serializer.deserialize(HmcHearingNoticeTaskData.class, waiting.getRawData()))
            .map(HmcHearingNoticeTaskData::getReceivedDateTime)
            .map(received -> received.equals(data.getReceivedDateTime()))
            .orElse(false);
    }

    static String instanceId(HmcHearingNoticeTaskData data) {
        return data.getHmcHearingId() + "-v" + data.getRequestVersion();
    }

    private Instant scheduledTo(String priority) {
        Instant now = ukClock.instant();
        if (!STANDARD_PRIORITY.equals(priority)) {
            return now;
        }
        ZonedDateTime nowInUk = now.atZone(UK_ZONE_ID);
        ZonedDateTime sendTimeToday = ZonedDateTime.of(nowInUk.toLocalDate(), standardSendTime, UK_ZONE_ID);
        return nowInUk.isAfter(sendTimeToday)
            ? sendTimeToday.plusDays(1).toInstant()
            : sendTimeToday.toInstant();
    }
}
