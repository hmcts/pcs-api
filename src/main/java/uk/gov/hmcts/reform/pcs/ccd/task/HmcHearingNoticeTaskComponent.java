package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HmcHearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;

/**
 * Runs the notice task scheduled for a hearing that HMC has listed: generates each recipient's new hearing notice
 * and adds it to the case file. A failed run, such as one for a hearing still missing mandatory data, is retried
 * with a backoff for about 24 hours (AC07), then logged as a technical error and removed. The failure is recorded
 * in the claim activity log on the first attempt and when the task gives up.
 *
 * <p>While the {@code hmc-integration-enabled} flag is off the task does nothing and is put back by the backoff
 * delay (AC09), so a hearing listed before the flag was turned off still gets its notice once it is back on.
 */
@Slf4j
@Component
public class HmcHearingNoticeTaskComponent {

    static final String HMC_HEARING_NOTICE_TASK_NAME = "hmc-hearing-notice-task";

    private static final String MDC_CASE_REFERENCE = "caseReference";
    private static final String MDC_HMC_HEARING_ID = "hmcHearingId";
    private static final String MDC_TASK_NAME = "taskName";
    private static final String MDC_TERMINAL_FAILURE = "terminalFailure";
    private static final String MDC_FAILURE_REASON = "failureReason";

    public static final TaskDescriptor<HmcHearingNoticeTaskData> HMC_HEARING_NOTICE_TASK_DESCRIPTOR =
        TaskDescriptor.of(HMC_HEARING_NOTICE_TASK_NAME, HmcHearingNoticeTaskData.class);

    private final HmcHearingNoticeService hmcHearingNoticeService;
    private final ClaimActivityLogService claimActivityLogService;
    private final HmcHearingNoticePackSender hmcHearingNoticePackSender;
    private final FeatureToggleService featureToggleService;
    private final int maxRetries;
    private final Duration backoffDelay;

    public HmcHearingNoticeTaskComponent(
        HmcHearingNoticeService hmcHearingNoticeService,
        ClaimActivityLogService claimActivityLogService,
        HmcHearingNoticePackSender hmcHearingNoticePackSender,
        FeatureToggleService featureToggleService,
        @Value("${hmc.hearing-notice.max-retries}") int maxRetries,
        @Value("${hmc.hearing-notice.backoff-delay-seconds}") Duration backoffDelay
    ) {
        this.hmcHearingNoticeService = hmcHearingNoticeService;
        this.claimActivityLogService = claimActivityLogService;
        this.hmcHearingNoticePackSender = hmcHearingNoticePackSender;
        this.featureToggleService = featureToggleService;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
    }

    @Bean
    public CustomTask<HmcHearingNoticeTaskData> hmcHearingNoticeTask() {
        return Tasks.custom(HMC_HEARING_NOTICE_TASK_DESCRIPTOR)
            .onFailure(FailureHandler.<HmcHearingNoticeTaskData>maxRetries(maxRetries)
                           .withBackoff(backoffDelay)
                           .thenRemove())
            .execute((taskInstance, executionContext) -> {
                HmcHearingNoticeTaskData data = taskInstance.getData();
                MDC.put(MDC_CASE_REFERENCE, String.valueOf(data.getCaseReference()));
                MDC.put(MDC_HMC_HEARING_ID, data.getHmcHearingId());
                MDC.put(MDC_TASK_NAME, HMC_HEARING_NOTICE_TASK_NAME);
                try {
                    if (!featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
                        log.info("HMC integration is off: hearing notice task {} for hearing {} on case {} not run, "
                                     + "trying again in {}", taskInstance.getId(), data.getHmcHearingId(),
                                 data.getCaseReference(), backoffDelay);
                        return (complete, operations) -> operations.reschedule(complete,
                            complete.getTimeDone().plus(backoffDelay));
                    }
                    log.info("Hearing notice task {} running for hearing {} version {} on case {}",
                             taskInstance.getId(), data.getHmcHearingId(), data.getRequestVersion(),
                             data.getCaseReference());
                    hmcHearingNoticeService.generateAndAttach(data);
                    postNotices(data);
                    return new CompletionHandler.OnCompleteRemove<>();
                } catch (Exception e) {
                    int attempt = executionContext.getExecution().consecutiveFailures + 1;
                    boolean finalAttempt = attempt > maxRetries;
                    if (finalAttempt) {
                        MDC.put(MDC_TERMINAL_FAILURE, "true");
                        MDC.put(MDC_FAILURE_REASON, e.getClass().getSimpleName());
                        log.error("Technical error: hearing notice generation permanently failed for hearing {} on "
                                      + "case {} after {} attempts", data.getHmcHearingId(), data.getCaseReference(),
                                  attempt, e);
                    } else {
                        log.warn("Hearing notice attempt {} failed for hearing {} on case {}: {}", attempt,
                                 data.getHmcHearingId(), data.getCaseReference(), e.getMessage());
                    }
                    if (attempt == 1 || finalAttempt) {
                        recordFailure(data, e, finalAttempt);
                    }
                    throw e;
                } finally {
                    MDC.remove(MDC_CASE_REFERENCE);
                    MDC.remove(MDC_HMC_HEARING_ID);
                    MDC.remove(MDC_TASK_NAME);
                    MDC.remove(MDC_TERMINAL_FAILURE);
                    MDC.remove(MDC_FAILURE_REASON);
                }
            });
    }

    // Posting is not retried with the task: the bulk print sweep sends anything this misses.
    private void postNotices(HmcHearingNoticeTaskData data) {
        try {
            hmcHearingNoticePackSender.sendHmcHearingNoticePacks(data.getCaseReference());
        } catch (Exception e) {
            log.error("Posting hearing notices for hearing {} on case {} failed", data.getHmcHearingId(),
                      data.getCaseReference(), e);
        }
    }

    private void recordFailure(HmcHearingNoticeTaskData data, Exception cause, boolean terminal) {
        try {
            claimActivityLogService.logGenerationFailure(data.getCaseReference(), null,
                GenerationDetails.forFailure(DocumentType.NOTICE_OF_HEARING, cause, terminal,
                                             "HMC hearing " + data.getHmcHearingId()));
        } catch (Exception e) {
            log.error("Failed to record hearing notice failure for hearing {}", data.getHmcHearingId(), e);
        }
    }
}
