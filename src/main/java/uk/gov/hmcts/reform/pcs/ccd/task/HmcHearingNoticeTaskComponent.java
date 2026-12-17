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
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcListingStatus;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Runs the notice task scheduled for a hearing that HMC has listed. Generating and sending the notice is not part of
 * this task yet (HDPI-9890): for now it checks the hearing's notice data and records that it is ready.
 */
@Slf4j
@Component
public class HmcHearingNoticeTaskComponent {

    static final String HMC_HEARING_NOTICE_TASK_NAME = "hmc-hearing-notice-task";

    private static final String MDC_CASE_REFERENCE = "caseReference";
    private static final String MDC_HMC_HEARING_ID = "hmcHearingId";
    private static final String MDC_TASK_NAME = "taskName";

    public static final TaskDescriptor<HmcHearingNoticeTaskData> HMC_HEARING_NOTICE_TASK_DESCRIPTOR =
        TaskDescriptor.of(HMC_HEARING_NOTICE_TASK_NAME, HmcHearingNoticeTaskData.class);

    private final HmcHearingService hmcHearingService;
    private final int maxRetries;
    private final Duration retryDelay;

    public HmcHearingNoticeTaskComponent(
        HmcHearingService hmcHearingService,
        @Value("${hmc-hearing-notice.request.max-retries}") int maxRetries,
        @Value("${hmc-hearing-notice.request.backoff-delay-seconds}") Duration retryDelay
    ) {
        this.hmcHearingService = hmcHearingService;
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
                    return run(taskInstance, executionContext);
                } finally {
                    MDC.remove(MDC_CASE_REFERENCE);
                    MDC.remove(MDC_HMC_HEARING_ID);
                    MDC.remove(MDC_TASK_NAME);
                }
            });
    }

    /**
     * The first run uses the data stored when the task was scheduled, fetched from HMC moments before. A retry gets
     * the hearing from HMC again, so data that was missing can arrive. The task is removed without a notice if the
     * hearing is no longer listed and fixed, or has been relisted under a newer HMC response version, which has a task
     * of its own. It fails, and so is retried, while mandatory data is still missing.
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

            Integer responseVersion = HmcHearingNoticeTaskData.responseVersion(hearing);
            if (responseVersion != null && !Objects.equals(responseVersion, data.getPlannedHearingVersion())) {
                log.info("Hearing notice task {} removed without a notice: hearing {} on case {} is now at planned "
                             + "version {}, not {}", taskInstance.getId(), data.getHmcHearingId(),
                         data.getCaseReference(), responseVersion, data.getPlannedHearingVersion());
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

        log.info("Hearing notice task {} ran for hearing {} planned version {} request version {} on case {}: "
                     + "notice data is ready", taskInstance.getId(), data.getHmcHearingId(),
                 data.getPlannedHearingVersion(), data.getRequestVersion(), data.getCaseReference());
        return new CompletionHandler.OnCompleteRemove<>();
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
}
