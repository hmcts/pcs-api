package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.model.OrderDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderDocumentService;

import java.time.Duration;

/**
 * Generates an issued order's document once the event that issued it has committed. The order is already issued,
 * so the job is never given up: after its first attempts it keeps its payload and retries hourly, logging an error
 * each time, until the document is added.
 */
@Slf4j
@Component
@AllArgsConstructor
public class OrderDocumentGenerationComponent {

    public static final TaskDescriptor<OrderDocumentTaskData> ORDER_DOCUMENT_TASK_DESCRIPTOR =
        TaskDescriptor.of("order-document-generation", OrderDocumentTaskData.class);

    private static final int MAX_RETRIES = 5;
    private static final Duration RETRY_AFTER = Duration.ofMinutes(1);
    private static final Duration RETRY_FAILED_EVERY = Duration.ofHours(1);

    private final OrderDocumentService orderDocumentService;

    @Bean
    public CustomTask<OrderDocumentTaskData> orderDocumentGenerationTask() {
        return Tasks.custom(ORDER_DOCUMENT_TASK_DESCRIPTOR)
            .onFailure(new RetryUntilGenerated())
            .execute((instance, context) -> {
                orderDocumentService.generateAndAttach(instance.getData());
                return new CompletionHandler.OnCompleteRemove<>();
            });
    }

    private static final class RetryUntilGenerated implements FailureHandler<OrderDocumentTaskData> {

        private final FailureHandler<OrderDocumentTaskData> backoff =
            new FailureHandler.ExponentialBackoffFailureHandler<>(RETRY_AFTER);
        private final FailureHandler<OrderDocumentTaskData> retryLater =
            new FailureHandler.OnFailureRetryLater<>(RETRY_FAILED_EVERY);

        @Override
        public void onFailure(ExecutionComplete complete, ExecutionOperations<OrderDocumentTaskData> operations) {
            int failures = complete.getExecution().consecutiveFailures + 1;
            if (failures <= MAX_RETRIES) {
                backoff.onFailure(complete, operations);
                return;
            }
            log.error("Issued order {} still has no document after {} attempts; retrying in {}",
                complete.getExecution().taskInstance.getId(), failures, RETRY_FAILED_EVERY,
                complete.getCause().orElse(null));
            retryLater.onFailure(complete, operations);
        }
    }
}
