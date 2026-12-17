package uk.gov.hmcts.reform.pcs.hearings.service;

import com.github.kagkarlsson.scheduler.SchedulerClient;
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
    private final FeatureToggleService featureToggleService;
    private final Clock ukClock;
    private final LocalTime standardSendTime;

    public HmcHearingNoticeScheduler(SchedulerClient schedulerClient,
                                     FeatureToggleService featureToggleService,
                                     @Qualifier("ukClock") Clock ukClock,
                                     @Value("${hmc-hearing-notice.standard-send-time}") String standardSendTime) {
        this.schedulerClient = schedulerClient;
        this.featureToggleService = featureToggleService;
        this.ukClock = ukClock;
        this.standardSendTime = LocalTime.parse(standardSendTime);
    }

    /**
     * Schedules the hearing notice task, unless HMC integration is off. An urgent hearing's task is due straight away,
     * a standard one's at the next standard send time (UK time), to fit the Xerox print run. Any other priority,
     * including none, is logged as a warning and due straight away. The task ID is the HMC hearing ID and planned
     * hearing version, so scheduling the same hearing and version again does nothing while its task is still waiting.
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
        boolean created = schedulerClient.scheduleIfNotExists(
            HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR
                .instance(instanceId)
                .data(data)
                .scheduledTo(scheduledTo)
        );

        if (created) {
            log.info("Created hearing notice task {} for hearing {} planned version {} on case {} with priority {}, "
                         + "scheduled for {}", instanceId, data.getHmcHearingId(), data.getPlannedHearingVersion(),
                     data.getCaseReference(), priority, scheduledTo);
        } else {
            log.info("Hearing notice task {} for hearing {} on case {} already exists: not scheduled again",
                     instanceId, data.getHmcHearingId(), data.getCaseReference());
        }
    }

    static String instanceId(HmcHearingNoticeTaskData data) {
        return data.getHmcHearingId() + "-p" + data.getPlannedHearingVersion();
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
