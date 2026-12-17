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
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;

import java.time.Duration;

/**
 * Runs the notice task scheduled for a hearing that HMC has listed. Generating and sending the notice is not part of
 * this task yet (HDPI-9890): for now it records that the hearing's notice data is ready.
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

    private final int maxRetries;
    private final Duration backoffDelay;

    public HmcHearingNoticeTaskComponent(
        @Value("${hmc-hearing-notice.request.max-retries}") int maxRetries,
        @Value("${hmc-hearing-notice.request.backoff-delay-seconds}") Duration backoffDelay
    ) {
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
                    log.info("Hearing notice task {} ran for hearing {} version {} on case {}: notice data is ready",
                             taskInstance.getId(), data.getHmcHearingId(), data.getRequestVersion(),
                             data.getCaseReference());
                    return new CompletionHandler.OnCompleteRemove<>();
                } finally {
                    MDC.remove(MDC_CASE_REFERENCE);
                    MDC.remove(MDC_HMC_HEARING_ID);
                    MDC.remove(MDC_TASK_NAME);
                }
            });
    }
}
