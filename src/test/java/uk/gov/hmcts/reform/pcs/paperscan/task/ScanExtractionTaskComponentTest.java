package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.CompletionHandler.OnCompleteReschedule;
import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService.Progress;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanExtractionTaskComponentTest {

    private static final int MAX_RETRIES = 3;
    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private ScanExtractionService scanExtractionService;
    @Mock
    private TaskInstance<ScanExtractionTaskData> taskInstance;
    @Mock
    private ExecutionContext executionContext;

    private CustomTask<ScanExtractionTaskData> task;

    @BeforeEach
    void setUp() {
        task = new ScanExtractionTaskComponent(scanExtractionService, MAX_RETRIES, Duration.ofSeconds(30),
                                               Duration.ofSeconds(3)).scanExtractionTask();
        when(taskInstance.getData()).thenReturn(
            ScanExtractionTaskData.builder().caseReference(String.valueOf(CASE_REFERENCE)).pollCount(2).build());
    }

    @Test
    void shouldRemoveTheTaskOnceTheExtractionIsComplete() {
        // Given
        when(scanExtractionService.advance(CASE_REFERENCE, 2)).thenReturn(Progress.COMPLETE);

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
    }

    @Test
    void shouldRescheduleItselfWithTheNextPollCountWhileTheExtractionIsRunning() {
        // Given
        when(scanExtractionService.advance(CASE_REFERENCE, 2)).thenReturn(Progress.POLL_AGAIN);

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(OnCompleteReschedule.class);
        assertThat(result).hasFieldOrPropertyWithValue("newData",
            ScanExtractionTaskData.builder().caseReference("1234").pollCount(3).build());
    }

    @Test
    void shouldLetARetryableFailureFailTheRunSoTheSchedulerRetriesIt() {
        // Given
        givenConsecutiveFailures(1);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new DocumentIntelligenceException("HTTP 503", true));

        // When / Then
        assertThatThrownBy(() -> task.execute(taskInstance, executionContext))
            .isInstanceOf(DocumentIntelligenceException.class);
        verify(scanExtractionService, never()).completeWithFailure(anyLong(), anyString());
    }

    @Test
    void shouldRecordTheFailureOnTheCaseOnceTheRetriesAreSpent() {
        // Given
        givenConsecutiveFailures(MAX_RETRIES);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new DocumentIntelligenceException("HTTP 503", true));

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(scanExtractionService).completeWithFailure(CASE_REFERENCE, "HTTP 503");
    }

    @Test
    void shouldStopQuietlyWhenTheCaseHasBeenDeleted() {
        // Given
        when(scanExtractionService.advance(CASE_REFERENCE, 2)).thenThrow(new CaseNotFoundException(CASE_REFERENCE));

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(scanExtractionService, never()).completeWithFailure(anyLong(), anyString());
    }

    @Test
    void shouldNotFailTheTaskWhenTheCaseWasDeletedBeforeTheFailureWasRecorded() {
        // Given
        givenConsecutiveFailures(0);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new DocumentIntelligenceException("HTTP 403", false));
        doThrow(new CaseNotFoundException(CASE_REFERENCE))
            .when(scanExtractionService).completeWithFailure(CASE_REFERENCE, "HTTP 403");

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
    }

    @Test
    void shouldRecordAPermanentFailureStraightAway() {
        // Given
        givenConsecutiveFailures(0);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new DocumentIntelligenceException("HTTP 403 (missing_role)", false));

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(scanExtractionService).completeWithFailure(CASE_REFERENCE, "HTTP 403 (missing_role)");
    }

    @Test
    void shouldNotShowTheCaseworkerTheMessageOfAnUnexpectedError() {
        // Given
        givenConsecutiveFailures(MAX_RETRIES);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new IllegalStateException("jdbc:postgresql://secret-host"));

        // When
        task.execute(taskInstance, executionContext);

        // Then
        verify(scanExtractionService).completeWithFailure(
            CASE_REFERENCE, "The scan could not be processed (IllegalStateException)");
    }

    @Test
    void shouldNotFailTheTaskWhenTheFailureCannotBeRecordedOnTheCase() {
        // Given
        givenConsecutiveFailures(MAX_RETRIES);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new DocumentIntelligenceException("HTTP 503", true));
        doThrow(new IllegalStateException("CCD is down"))
            .when(scanExtractionService).completeWithFailure(CASE_REFERENCE, "HTTP 503");

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
    }

    @Test
    void shouldStopWhenTheRunLostARaceWithACaseworkerReviewingTheClaim() {
        // Given
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new ObjectOptimisticLockingFailureException(PaperScanEntity.class, "id"));
        when(scanExtractionService.extractionFinished(CASE_REFERENCE)).thenReturn(true);

        // When
        CompletionHandler<ScanExtractionTaskData> result = task.execute(taskInstance, executionContext);

        // Then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(scanExtractionService, never()).completeWithFailure(anyLong(), anyString());
    }

    @Test
    void shouldRetryWhenALockFailureLeavesTheExtractionUnfinished() {
        // Given
        givenConsecutiveFailures(0);
        when(scanExtractionService.advance(CASE_REFERENCE, 2))
            .thenThrow(new ObjectOptimisticLockingFailureException(PaperScanEntity.class, "id"));
        when(scanExtractionService.extractionFinished(CASE_REFERENCE)).thenReturn(false);

        // When / Then
        assertThatThrownBy(() -> task.execute(taskInstance, executionContext))
            .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    private void givenConsecutiveFailures(int consecutiveFailures) {
        Execution execution = new Execution(Instant.now(), taskInstance);
        execution.consecutiveFailures = consecutiveFailures;
        when(executionContext.getExecution()).thenReturn(execution);
    }
}
