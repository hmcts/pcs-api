package uk.gov.hmcts.reform.pcs.hearings.notice;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;

/**
 * Schedules the New Hearing Notice emails for a listed hearing once its notices are attached. There is one email task
 * per planned hearing version, as the notice task is, so building the notices again for the same listing emails
 * nobody twice, while a relisting, which adds a planned version, is emailed again.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NewHearingNoticeEmailScheduler {

    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;

    public void schedule(NewHearingNoticeEmailTaskData data) {
        if (!featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
            log.info("HMC integration is off: new hearing notice email not scheduled for hearing {} on case {}",
                     data.getHmcHearingId(), data.getCaseReference());
            return;
        }
        String instanceId = instanceId(data);
        boolean created = schedulerClient.scheduleIfNotExists(
            NewHearingNoticeEmailTaskComponent.TASK_DESCRIPTOR
                .instance(instanceId)
                .data(data)
                .scheduledTo(Instant.now()));
        log.info(created
                     ? "Scheduled new hearing notice email task {} for case {}"
                     : "New hearing notice email task {} for case {} already exists: not scheduled again",
                 instanceId, data.getCaseReference());
    }

    static String instanceId(NewHearingNoticeEmailTaskData data) {
        return data.getHmcHearingId() + "-p" + data.getPlannedHearingVersion();
    }
}
