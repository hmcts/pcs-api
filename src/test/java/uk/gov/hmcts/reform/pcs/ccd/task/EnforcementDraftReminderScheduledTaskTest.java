package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDraftReminderService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EnforcementDraftReminderScheduledTaskTest {

    private static final int DISCARD_AFTER_DAYS = 30;
    private static final int REMIND_DAYS_BEFORE_DELETION = 14;
    private static final int MAX_RETRIES = 3;
    private static final String TASK_NAME = "enforcement-draft-reminder-task";

    @Mock
    private EnforcementDraftReminderService enforcementDraftReminderService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ExecutionOperations<Void> executionOperations;

    private EnforcementDraftReminderScheduledTask underTest;

    @BeforeEach
    void beforeEach() {
        underTest = newScheduledTask("DAILY|02:00", REMIND_DAYS_BEFORE_DELETION);
        when(featureToggleService.isEnabled(ENFORCEMENT)).thenReturn(true);
    }

    @Test
    void shouldNotSendRemindersWhenEnforcementIsNotEnabled() {
        // Given
        when(featureToggleService.isEnabled(ENFORCEMENT)).thenReturn(false);

        // When
        underTest.runSweep();

        // Then
        verify(enforcementDraftReminderService, never()).sendDraftRemindersBatch(anyInt(), anyInt());
    }

    @Test
    void shouldSendRemindersUsingTheDeletionPeriodAndReminderDays() {
        // When
        underTest.runSweep();

        // Then
        verify(enforcementDraftReminderService)
                .sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);
    }

    @Test
    void shouldPropagateExceptionWhenSendingRemindersFails() {
        // Given
        RuntimeException exception = new RuntimeException("Reminders failed");
        doThrow(exception)
                .when(enforcementDraftReminderService)
                .sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // When
        RuntimeException thrown = assertThrows(RuntimeException.class, () -> underTest.runSweep());

        // Then
        assertSame(exception, thrown);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, DISCARD_AFTER_DAYS, DISCARD_AFTER_DAYS + 1})
    void shouldRejectReminderDaysOutsideTheDeletionPeriod(int remindDaysBeforeDeletion) {
        assertThatThrownBy(() -> newScheduledTask("DAILY|02:00", remindDaysBeforeDeletion))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("remind-days-before-deletion");
    }

    @Test
    void shouldBuildRecurringTaskWithExpectedName() {
        // When
        RecurringTask<Void> task = underTest.enforcementDraftReminderTask();

        // Then
        assertThat(task).isNotNull();
        assertThat(task.getName()).isEqualTo(TASK_NAME);
    }

    @Test
    void shouldFailToBuildTaskWhenScheduleIsInvalid() {
        // Given
        EnforcementDraftReminderScheduledTask misconfigured =
                newScheduledTask("NOT_A_SCHEDULE", REMIND_DAYS_BEFORE_DELETION);

        // When / Then
        assertThatThrownBy(misconfigured::enforcementDraftReminderTask)
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void shouldRunSweepWhenTaskIsExecuted() {
        // Given
        RecurringTask<Void> task = underTest.enforcementDraftReminderTask();

        // When
        task.execute(taskInstance(), null);

        // Then
        verify(enforcementDraftReminderService)
                .sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);
    }

    @Test
    void shouldRescheduleWhenRetriesRemain() {
        // Given
        FailureHandler<Void> failureHandler = underTest.enforcementDraftReminderTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(0), executionOperations);

        // Then
        verify(executionOperations).reschedule(any(ExecutionComplete.class), any(Instant.class));
        verify(executionOperations, never()).stop();
    }

    @Test
    void shouldStopWhenMaxRetriesExceeded() {
        // Given
        FailureHandler<Void> failureHandler = underTest.enforcementDraftReminderTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(MAX_RETRIES), executionOperations);

        // Then
        verify(executionOperations).stop();
        verify(executionOperations, never()).reschedule(any(ExecutionComplete.class), any(Instant.class));
    }

    private EnforcementDraftReminderScheduledTask newScheduledTask(String schedule, int remindDaysBeforeDeletion) {
        return new EnforcementDraftReminderScheduledTask(schedule, DISCARD_AFTER_DAYS, remindDaysBeforeDeletion,
                MAX_RETRIES, Duration.ofSeconds(10), enforcementDraftReminderService, featureToggleService
        );
    }

    private static TaskInstance<Void> taskInstance() {
        return new TaskInstance<>(TASK_NAME, RecurringTask.INSTANCE);
    }

    private static ExecutionComplete failedExecution(int consecutiveFailures) {
        Instant now = Instant.now();
        Execution execution = new Execution(
                now, taskInstance(), false, null, null, null, consecutiveFailures, null, 1L);
        return ExecutionComplete.failure(execution, now.minusSeconds(1), now, new RuntimeException("Reminders failed"));
    }
}
