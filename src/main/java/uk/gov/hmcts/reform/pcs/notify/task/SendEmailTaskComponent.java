package uk.gov.hmcts.reform.pcs.notify.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.notify.config.NotificationErrorHandler;
import uk.gov.hmcts.reform.pcs.notify.config.NotificationErrorHandler.NotificationStatusUpdate;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.model.SendEmailTaskData;
import uk.gov.hmcts.reform.pcs.notify.exception.PermanentNotificationException;
import uk.gov.hmcts.reform.pcs.notify.exception.TemporaryNotificationException;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.service.notify.NotificationClientException;
import uk.gov.service.notify.SendEmailResponse;
import uk.gov.service.notify.NotificationClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.notify.task.VerifyEmailTaskComponent.verifyEmailTask;

@Component
@Slf4j
public class SendEmailTaskComponent {
    private static final String SEND_EMAIL_TASK_NAME = "send-email-task";

    public static final TaskDescriptor<SendEmailTaskData> sendEmailTask =
        TaskDescriptor.of(SEND_EMAIL_TASK_NAME, SendEmailTaskData.class);

    private final NotificationService notificationService;
    private final NotificationClient notificationClient;
    private final NotificationErrorHandler errorHandler;
    private final NotificationRepository notificationRepository;
    private final FeatureToggleService featureToggleService;
    private final int maxRetriesSendEmail;
    private final Duration sendingBackoffDelay;
    private final Duration statusCheckTaskDelay;

    @Autowired
    public SendEmailTaskComponent(
        NotificationService notificationService,
        NotificationClient notificationClient,
        NotificationErrorHandler errorHandler,
        NotificationRepository notificationRepository,
        FeatureToggleService featureToggleService,
        @Value("${notify.send-email.max-retries}") int maxRetriesSendEmail,
        @Value("${notify.send-email.backoff-delay-seconds}") Duration sendingBackoffDelay,
        @Value("${notify.check-status.task-delay-seconds}") Duration statusCheckTaskDelay
    ) {
        this.notificationService = notificationService;
        this.notificationClient = notificationClient;
        this.errorHandler = errorHandler;
        this.notificationRepository = notificationRepository;
        this.featureToggleService = featureToggleService;
        this.maxRetriesSendEmail = maxRetriesSendEmail;
        this.sendingBackoffDelay = sendingBackoffDelay;
        this.statusCheckTaskDelay = statusCheckTaskDelay;
    }

    /**
     * Defines a custom task for sending email notifications by interacting with the
     * notification client and processing the associated state. The task uses a retry
     * mechanism with exponential backoff in case of failures, up to the configured
     * maximum number of retries. On successful execution, the task initiates the
     * verification of the sent email's delivery status.
     * The method includes error handling for various scenarios, such as permanent
     * notification failures, temporary failures, and missing notifications. Updates
     * the notification state in the system following the email sending process.
     *
     * @return the custom task for sending email notifications
     */
    @Bean
    public CustomTask<SendEmailTaskData> sendEmailTask() {
        return Tasks.custom(sendEmailTask)
            .onFailure(new FailureHandler.MaxRetriesFailureHandler<>(
                maxRetriesSendEmail,
                new FailureHandler.ExponentialBackoffFailureHandler<>(sendingBackoffDelay)
            ))
            .execute((taskInstance, executionContext) -> {
                SendEmailTaskData taskData = taskInstance.getData();
                log.info("Processing send email task: {} with DB notification ID: {}",
                         taskData.getId(), taskData.getDbNotificationId());

                Optional<CaseNotification> notificationOpt = notificationRepository.findById(
                    taskData.getDbNotificationId());
                if (notificationOpt.isEmpty()) {
                    log.error("Notification not found with ID: {}", taskData.getDbNotificationId());
                    return new CompletionHandler.OnCompleteRemove<>();
                }

                CaseNotification caseNotification = notificationOpt.get();

                if (taskData.isCaseManagementR2Required()
                    && !featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)) {
                    log.info("Deferring hearing email {}: case management release 2 is off", taskData.getId());
                    return new CompletionHandler.OnCompleteReplace<>(currentInstance ->
                        SchedulableInstance.of(currentInstance, Instant.now().plus(statusCheckTaskDelay)));
                }

                try {
                    final String templateId = taskData.getTemplateId();
                    final String destinationAddress = taskData.getEmailAddress();
                    final Map<String, Object> personalisation = taskData.getPersonalisation();
                    final String referenceId = UUID.randomUUID().toString();

                    SendEmailResponse response = notificationClient.sendEmail(
                        templateId,
                        destinationAddress,
                        personalisation,
                        referenceId
                    );

                    if (response.getNotificationId() == null) {
                        log.error("Email service returned null notification ID for task: {}", taskData.getId());
                        throw new PermanentNotificationException("Null notification ID from email service",
                                                                    new IllegalStateException(
                                                                        "Email service returned null notification ID"));
                    }

                    notificationService.updateNotificationAfterSending(taskData.getDbNotificationId(), response);

                    String notificationId = response.getNotificationId().toString();
                    log.info("Request sent successfully. Notification ID: {}", notificationId);

                    SendEmailTaskData nextState = taskData.toBuilder()
                        .notificationId(notificationId)
                        .build();

                    return new CompletionHandler.OnCompleteReplace<>(
                        currentInstance -> SchedulableInstance.of(
                            new TaskInstance<>(
                                verifyEmailTask
                                    .getTaskName(),
                                currentInstance.getId(), nextState),
                            Instant.now().plus(statusCheckTaskDelay)
                        )
                    );
                } catch (NotificationClientException e) {
                    log.error("NotificationClient error sending email: {}", e.getMessage(), e);

                    if (isPermanentFailure(e)) {
                        errorHandler.handleSendEmailException(
                            e,
                            caseNotification,
                            UUID.randomUUID().toString(),
                            this::updateNotificationFromStatusUpdate
                        );
                        return new CompletionHandler.OnCompleteRemove<>();
                    } else {
                        throw new TemporaryNotificationException("Email temporarily failed to send.", e);
                    }
                }
            });
    }

    private void updateNotificationFromStatusUpdate(NotificationStatusUpdate statusUpdate) {
        notificationService.updateNotificationStatus(
            statusUpdate.notification().getId(),
            statusUpdate.status().toString()
        );
    }

    private boolean isPermanentFailure(NotificationClientException e) {
        int httpStatusCode = e.getHttpResult();
        return httpStatusCode == 400 || httpStatusCode == 403;
    }
}
