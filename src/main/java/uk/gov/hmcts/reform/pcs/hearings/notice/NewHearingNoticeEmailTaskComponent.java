package uk.gov.hmcts.reform.pcs.hearings.notice;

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

import java.time.Duration;

/**
 * Sends the New Hearing Notice emails for a listed hearing, separately from generating its notice document, so a
 * failure in one never repeats the other. A failed attempt is retried after the backoff delay; once every retry has
 * failed (24 hours by default) the failure is logged as terminal and the task is removed.
 */
@Slf4j
@Component
public class NewHearingNoticeEmailTaskComponent {

    static final String TASK_NAME = "new-hearing-notice-email-task";

    private static final String MDC_CASE_REFERENCE = "caseReference";
    private static final String MDC_HMC_HEARING_ID = "hmcHearingId";
    private static final String MDC_TASK_NAME = "taskName";
    private static final String MDC_TERMINAL_FAILURE = "terminalFailure";
    private static final String MDC_FAILURE_REASON = "failureReason";

    public static final TaskDescriptor<NewHearingNoticeEmailTaskData> TASK_DESCRIPTOR =
        TaskDescriptor.of(TASK_NAME, NewHearingNoticeEmailTaskData.class);

    private final NewHearingNoticeEmailService emailService;
    private final int maxRetries;
    private final Duration backoffDelay;

    public NewHearingNoticeEmailTaskComponent(
        NewHearingNoticeEmailService emailService,
        @Value("${new-hearing-notice-email.max-retries}") int maxRetries,
        @Value("${new-hearing-notice-email.backoff-delay-seconds}") Duration backoffDelay
    ) {
        this.emailService = emailService;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
    }

    @Bean
    public CustomTask<NewHearingNoticeEmailTaskData> newHearingNoticeEmailTask() {
        return Tasks.custom(TASK_DESCRIPTOR)
            .onFailure(FailureHandler.<NewHearingNoticeEmailTaskData>maxRetries(maxRetries)
                           .withBackoff(backoffDelay)
                           .thenRemove())
            .execute((taskInstance, executionContext) -> {
                NewHearingNoticeEmailTaskData data = taskInstance.getData();
                MDC.put(MDC_CASE_REFERENCE, String.valueOf(data.getCaseReference()));
                MDC.put(MDC_HMC_HEARING_ID, data.getHmcHearingId());
                MDC.put(MDC_TASK_NAME, TASK_NAME);
                try {
                    emailService.sendEmails(data);
                    return new CompletionHandler.OnCompleteRemove<>();
                } catch (RuntimeException e) {
                    int attempt = executionContext.getExecution().consecutiveFailures + 1;
                    if (attempt > maxRetries) {
                        MDC.put(MDC_TERMINAL_FAILURE, "true");
                        MDC.put(MDC_FAILURE_REASON, e.getClass().getSimpleName());
                        log.error("New hearing notice email permanently failed for hearing {} planned version {} "
                                      + "on case {} after {} attempts", data.getHmcHearingId(),
                                  data.getPlannedHearingVersion(), data.getCaseReference(), attempt, e);
                    } else {
                        log.warn("New hearing notice email attempt {} failed for hearing {} on case {}; retrying",
                                 attempt, data.getHmcHearingId(), data.getCaseReference(), e);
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
}
