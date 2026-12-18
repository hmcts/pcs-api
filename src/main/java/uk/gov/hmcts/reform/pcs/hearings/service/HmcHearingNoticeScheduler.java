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
import java.util.Comparator;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@Slf4j
@Component
public class HmcHearingNoticeScheduler {

    static final String URGENT_PRIORITY = "Urgent";
    static final String STANDARD_PRIORITY = "Standard";

    // Later request versions are newer; within one, later received listings are. A missing value is the oldest.
    private static final Comparator<HmcHearingNoticeTaskData> LISTING_ORDER =
        Comparator.comparing(HmcHearingNoticeTaskData::getRequestVersion,
                             Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(HmcHearingNoticeTaskData::getReceivedDateTime,
                           Comparator.nullsFirst(Comparator.naturalOrder()));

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
     * including none, is logged as a warning and due straight away. A hearing has one task, its ID the HMC hearing
     * ID, because only its first notice is sent this way. Until that task runs, every change to the hearing is still
     * the first notice: an amended request (a new request version) or a relisting (List Assist can relist, for example
     * on a new date, without a new request version) gives the waiting task the new listing and due time. A repeated
     * message, or one older than the listing the task holds, leaves it as it is. A task running at that moment cannot
     * be changed: the scheduler client throws, and the HMC message is delivered again later.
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

        Optional<HmcHearingNoticeTaskData> waiting = waitingTaskData(instanceId);
        if (waiting.isPresent() && LISTING_ORDER.compare(data, waiting.get()) <= 0) {
            log.info("Hearing notice task {} for hearing {} on case {} already has this or a later listing (request "
                         + "version {} received {}): not changed by request version {} received {}", instanceId,
                     data.getHmcHearingId(), data.getCaseReference(), waiting.get().getRequestVersion(),
                     waiting.get().getReceivedDateTime(), data.getRequestVersion(), data.getReceivedDateTime());
            return;
        }

        schedulerClient.reschedule(task);
        log.info("Updated hearing notice task {} for hearing {} request version {} on case {} with its latest "
                     + "listing, priority {}, scheduled for {}", instanceId, data.getHmcHearingId(),
                 data.getRequestVersion(), data.getCaseReference(), priority, scheduledTo);
    }

    // The client knows no tasks, so it hands back the waiting task's data still serialized.
    private Optional<HmcHearingNoticeTaskData> waitingTaskData(String instanceId) {
        return schedulerClient.getScheduledExecution(
                TaskInstanceId.of(HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName(),
                                  instanceId))
            .map(waiting -> serializer.deserialize(HmcHearingNoticeTaskData.class, waiting.getRawData()));
    }

    static String instanceId(HmcHearingNoticeTaskData data) {
        return data.getHmcHearingId();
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
