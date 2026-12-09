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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.DraftEnforcementDeletionService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EnforcementDraftDeletionScheduledTaskTest {

    private static final int DISCARD_AFTER_DAYS = 30;
    private static final int MAX_RETRIES = 3;
    private static final String TASK_NAME = "enforcement-draft-deletion-task";

    @Mock
    private DraftEnforcementDeletionService draftEnforcementDeletionService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ExecutionOperations<Void> executionOperations;

    private EnforcementDraftDeletionScheduledTask underTest;

    @BeforeEach
    void beforeEach() {
        underTest = newScheduledTask("FIXED_DELAY|180s");
        when(featureToggleService.isEnabled(ENFORCEMENT)).thenReturn(true);
    }

    @Test
    void shouldIgnoreDraftDeletionWhenNotEnabled() {
        // Given
        when(featureToggleService.isEnabled(ENFORCEMENT)).thenReturn(false);

        // When
        underTest.runSweep();

        // Then
        verify(draftEnforcementDeletionService, never()).markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService, never())
                .markCasesRequestedForDeletionAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService, never()).deleteCasesMarkedAsDraftDiscarded(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldDeleteDraftEnforcementApplicationsOlderThanConfiguredNumberOfDays() {
        // Given / When
        underTest.runSweep();

        // Then
        verify(draftEnforcementDeletionService).markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService)
                .markCasesRequestedForDeletionAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService).deleteCasesMarkedAsDraftDiscarded(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldPropagateExceptionWhenDraftDeletionFails() {
        // Given
        RuntimeException exception = new RuntimeException("Deletion failed");
        doThrow(exception)
                .when(draftEnforcementDeletionService)
                .markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // When
        RuntimeException thrown = assertThrows(RuntimeException.class, () -> underTest.runSweep());

        verify(draftEnforcementDeletionService).markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);
        assertSame(exception, thrown);
    }

    @Test
    void shouldBuildRecurringTaskWithExpectedName() {
        // When
        RecurringTask<Void> task = underTest.enforcementDraftDeletionTask();

        // Then
        assertThat(task).isNotNull();
        assertThat(task.getName()).isEqualTo(TASK_NAME);
    }

    @Test
    void shouldBuildRecurringTaskWithFixedDelaySchedule() {
        // When / Then
        assertThatCode(underTest::enforcementDraftDeletionTask).doesNotThrowAnyException();
    }

    @Test
    void shouldFailToBuildTaskWhenScheduleIsInvalid() {
        // Given
        EnforcementDraftDeletionScheduledTask misconfigured = newScheduledTask("NOT_A_SCHEDULE");

        // When / Then
        assertThatThrownBy(misconfigured::enforcementDraftDeletionTask)
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void shouldRunSweepWhenTaskIsExecuted() {
        // Given
        RecurringTask<Void> task = underTest.enforcementDraftDeletionTask();

        // When
        task.execute(taskInstance(), null);

        // Then
        verify(draftEnforcementDeletionService).markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService)
                .markCasesRequestedForDeletionAsDraftDiscarded(DISCARD_AFTER_DAYS);
        verify(draftEnforcementDeletionService).deleteCasesMarkedAsDraftDiscarded(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldRescheduleWhenRetriesRemain() {
        // Given
        FailureHandler<Void> failureHandler = underTest.enforcementDraftDeletionTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(0), executionOperations);

        // Then
        verify(executionOperations).reschedule(any(ExecutionComplete.class), any(Instant.class));
        verify(executionOperations, never()).stop();
    }

    @Test
    void shouldStopWhenMaxRetriesExceeded() {
        // Given
        FailureHandler<Void> failureHandler = underTest.enforcementDraftDeletionTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(MAX_RETRIES), executionOperations);

        // Then
        verify(executionOperations).stop();
        verify(executionOperations, never()).reschedule(any(ExecutionComplete.class), any(Instant.class));
    }

    private EnforcementDraftDeletionScheduledTask newScheduledTask(String schedule) {
        return new EnforcementDraftDeletionScheduledTask(schedule, DISCARD_AFTER_DAYS, MAX_RETRIES,
                Duration.ofSeconds(10), draftEnforcementDeletionService,
                featureToggleService
        );
    }

    private static TaskInstance<Void> taskInstance() {
        return new TaskInstance<>(TASK_NAME, RecurringTask.INSTANCE);
    }

    private static ExecutionComplete failedExecution(int consecutiveFailures) {
        Instant now = Instant.now();
        Execution execution = new Execution(
                now, taskInstance(), false, null, null, null, consecutiveFailures, null, 1L);
        return ExecutionComplete.failure(execution, now.minusSeconds(1), now, new RuntimeException("Deletion failed"));
    }
}