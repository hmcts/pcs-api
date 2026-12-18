package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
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
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcListingStatus;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Runs the notice task scheduled for a hearing that HMC has listed: generates each recipient's new hearing notice
 * and adds it to the case file. A failed run, such as one for a hearing still missing mandatory data, is retried
 * every retry delay for about 24 hours (AC07), then logged as a technical error and removed. The failure is recorded
 * in the claim activity log on the first attempt and when the task gives up.
 *
 * <p>While the {@code hmc-integration-enabled} flag is off the task does nothing and is put back by the retry delay
 * (AC09), so a hearing listed before the flag was turned off still gets its notice once it is back on.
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

    private final HmcHearingService hmcHearingService;
    private final HearingNoticeService hearingNoticeService;
    private final HearingNoticePackSender hearingNoticePackSender;
    private final ClaimActivityLogService claimActivityLogService;
    private final FeatureToggleService featureToggleService;
    private final int maxRetries;
    private final Duration retryDelay;

    public HmcHearingNoticeTaskComponent(
        HmcHearingService hmcHearingService,
        HearingNoticeService hearingNoticeService,
        HearingNoticePackSender hearingNoticePackSender,
        ClaimActivityLogService claimActivityLogService,
        FeatureToggleService featureToggleService,
        @Value("${hmc-hearing-notice.request.max-retries}") int maxRetries,
        @Value("${hmc-hearing-notice.request.backoff-delay-seconds}") Duration retryDelay
    ) {
        this.hmcHearingService = hmcHearingService;
        this.hearingNoticeService = hearingNoticeService;
        this.hearingNoticePackSender = hearingNoticePackSender;
        this.claimActivityLogService = claimActivityLogService;
        this.featureToggleService = featureToggleService;
        this.maxRetries = maxRetries;
        this.retryDelay = retryDelay;
    }

    @Bean
    public CustomTask<HmcHearingNoticeTaskData> hmcHearingNoticeTask() {
        return Tasks.custom(HMC_HEARING_NOTICE_TASK_DESCRIPTOR)
            // A fixed delay between retries, so the task keeps trying for maxRetries x retryDelay
            .onFailure(FailureHandler.<HmcHearingNoticeTaskData>maxRetries(maxRetries)
                           .retryEvery(retryDelay)
                           .thenRemove(HmcHearingNoticeTaskComponent::logRetriesExhausted))
            .execute((taskInstance, executionContext) -> {
                HmcHearingNoticeTaskData data = taskInstance.getData();
                MDC.put(MDC_CASE_REFERENCE, String.valueOf(data.getCaseReference()));
                MDC.put(MDC_HMC_HEARING_ID, data.getHmcHearingId());
                MDC.put(MDC_TASK_NAME, HMC_HEARING_NOTICE_TASK_NAME);
                try {
                    if (!featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
                        log.info("HMC integration is off: hearing notice task {} for hearing {} on case {} not run, "
                                     + "trying again in {}", taskInstance.getId(), data.getHmcHearingId(),
                                 data.getCaseReference(), retryDelay);
                        return (complete, operations) -> operations.reschedule(complete,
                            complete.getTimeDone().plus(retryDelay));
                    }                    
                    return run(taskInstance, executionContext);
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

    /**
     * The first run uses the data stored when the task was scheduled. A retry gets the hearing from HMC again, so data
     * that was missing can arrive. The task is removed without a notice if the hearing is no longer listed and fixed,
     * or its request has been amended to a newer version, which has a task of its own. It fails, and so is retried,
     * while mandatory data is still missing. Otherwise it generates and attaches the notices.
     */
    private CompletionHandler<HmcHearingNoticeTaskData> run(TaskInstance<HmcHearingNoticeTaskData> taskInstance,
                                                            ExecutionContext executionContext) {
        HmcHearingNoticeTaskData data = taskInstance.getData();
        int failures = executionContext.getExecution().consecutiveFailures;

        if (failures > 0) {
            GetHearingResponse hearing =
                hmcHearingService.getHearing(String.valueOf(data.getCaseReference()), data.getHmcHearingId());

            String hmcStatus = hearing.getRequestDetails() == null ? null : hearing.getRequestDetails().getStatus();
            String listingStatus = hearing.getHearingResponse() == null
                ? null : hearing.getHearingResponse().getListingStatus();
            if (!HmcListingStatus.isListedAndFixed(hmcStatus, listingStatus)) {
                log.info("Hearing notice task {} removed without a notice: hearing {} on case {} has HMC status {} "
                             + "and listing status {}", taskInstance.getId(), data.getHmcHearingId(),
                         data.getCaseReference(), hmcStatus, listingStatus);
                return new CompletionHandler.OnCompleteRemove<>();
            }

            Integer requestVersion = HmcHearingNoticeTaskData.requestVersionNumber(hearing);
            if (requestVersion != null
                && !Objects.equals(requestVersion, data.getRequestVersion())) {
                log.info("Hearing notice task {} removed without a notice: hearing {} on case {} is now at request "
                             + "version {}, not {}", taskInstance.getId(), data.getHmcHearingId(),
                         data.getCaseReference(), requestVersion, data.getRequestVersion());
                return new CompletionHandler.OnCompleteRemove<>();
            }

            data = data.withHearing(hearing);
        }

        List<String> missing = data.missingFields();
        if (!missing.isEmpty()) {
            throw new MissingHearingNoticeDataException(
                "Hearing %s on case %s is missing %s".formatted(data.getHmcHearingId(), data.getCaseReference(),
                                                                String.join(", ", missing)));
        }

        log.info("Hearing notice task {} running for hearing {} request version {} on case {}", taskInstance.getId(),
                 data.getHmcHearingId(), data.getRequestVersion(), data.getCaseReference());
        hearingNoticeService.generateAndAttach(data);
        postNotices(data);
        return new CompletionHandler.OnCompleteRemove<>();
    }

    // Posting is not retried with the task: the bulk print sweep sends anything this misses.
    private void postNotices(HmcHearingNoticeTaskData data) {
        try {
            hearingNoticePackSender.sendHmcHearingNoticePacks(data.getCaseReference());
        } catch (Exception e) {
            log.error("Posting hearing notices for hearing {} on case {} failed", data.getHmcHearingId(),
                      data.getCaseReference(), e);
        }
    }

    private static void logRetriesExhausted(ExecutionComplete executionComplete) {
        Object data = executionComplete.getExecution().taskInstance.getData();
        String reason = executionComplete.getCause().map(Throwable::getMessage).orElse("unknown");
        if (data instanceof HmcHearingNoticeTaskData taskData) {
            log.error("Hearing notice task {} gave up after {} failures: no notice for hearing {} on case {}. Last "
                          + "failure: {}", executionComplete.getExecution().getId(),
                      executionComplete.getExecution().consecutiveFailures + 1, taskData.getHmcHearingId(),
                      taskData.getCaseReference(), reason);
        } else {
            log.error("Hearing notice task {} gave up after {} failures. Last failure: {}",
                      executionComplete.getExecution().getId(),
                      executionComplete.getExecution().consecutiveFailures + 1, reason);
        }
    }

    /** Thrown while the hearing is missing data a notice needs, so the task is retried. */
    static class MissingHearingNoticeDataException extends RuntimeException {
        MissingHearingNoticeDataException(String message) {
            super(message);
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
