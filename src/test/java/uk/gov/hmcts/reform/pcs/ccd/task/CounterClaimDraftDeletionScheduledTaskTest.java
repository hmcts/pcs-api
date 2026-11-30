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
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimDraftDiscardService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CounterClaimDraftDeletionScheduledTaskTest {

    private static final int DISCARD_AFTER_DAYS = 90;
    private static final int MAX_RETRIES = 3;
    private static final String TASK_NAME = "counterclaim-draft-deletion-task";

    @Mock
    private CounterClaimDraftDiscardService counterClaimDraftDiscardService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ExecutionOperations<Void> executionOperations;

    private CounterClaimDraftDeletionScheduledTask underTest;

    @BeforeEach
    void beforeEach() {
        underTest = newScheduledTask("DAILY|02:00");
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
    }

    @Test
    void shouldNotDiscardCounterClaimsWhenNotEnabled() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);

        // When
        underTest.runSweep();

        // Then
        verify(counterClaimDraftDiscardService, never()).discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldDiscardCounterClaimsOlderThanConfiguredNumberOfDays() {
        // Given / When
        underTest.runSweep();

        // Then
        verify(counterClaimDraftDiscardService).discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldPropagateExceptionWhenDraftDeletionFails() {
        // Given
        RuntimeException exception = new RuntimeException("Deletion failed");
        doThrow(exception)
            .when(counterClaimDraftDiscardService)
            .discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // When
        RuntimeException thrown = assertThrows(RuntimeException.class, () -> underTest.runSweep());

        verify(counterClaimDraftDiscardService).discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);
        assertSame(exception, thrown);
    }

    @Test
    void shouldBuildRecurringTaskWithExpectedName() {
        // When
        RecurringTask<Void> task = underTest.counterClaimDraftDeletionTask();

        // Then
        assertThat(task).isNotNull();
        assertThat(task.getName()).isEqualTo(TASK_NAME);
    }

    @Test
    void shouldFailToBuildTaskWhenScheduleIsInvalid() {
        // Given
        CounterClaimDraftDeletionScheduledTask misconfigured = newScheduledTask("NOT_A_SCHEDULE");

        // When / Then
        assertThatThrownBy(misconfigured::counterClaimDraftDeletionTask)
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void shouldRunSweepWhenTaskIsExecuted() {
        // Given
        RecurringTask<Void> task = underTest.counterClaimDraftDeletionTask();

        // When
        task.execute(taskInstance(), null);

        // Then
        verify(counterClaimDraftDiscardService).discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);
    }

    @Test
    void shouldRescheduleWhenRetriesRemain() {
        // Given
        FailureHandler<Void> failureHandler = underTest.counterClaimDraftDeletionTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(0), executionOperations);

        // Then
        verify(executionOperations).reschedule(any(ExecutionComplete.class), any(Instant.class));
        verify(executionOperations, never()).stop();
    }

    @Test
    void shouldStopWhenMaxRetriesExceeded() {
        // Given
        FailureHandler<Void> failureHandler = underTest.counterClaimDraftDeletionTask().getFailureHandler();

        // When
        failureHandler.onFailure(failedExecution(MAX_RETRIES), executionOperations);

        // Then
        verify(executionOperations).stop();
        verify(executionOperations, never()).reschedule(any(ExecutionComplete.class), any(Instant.class));
    }

    private CounterClaimDraftDeletionScheduledTask newScheduledTask(String schedule) {
        return new CounterClaimDraftDeletionScheduledTask(schedule, DISCARD_AFTER_DAYS, MAX_RETRIES,
                                                            Duration.ofSeconds(10), counterClaimDraftDiscardService,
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
