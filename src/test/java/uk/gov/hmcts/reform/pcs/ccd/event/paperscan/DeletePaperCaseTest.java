package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.TaskInstanceId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.TTL;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskComponent;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeletePaperCaseTest extends BaseEventTest {

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private SchedulerClient schedulerClient;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new DeletePaperCase(paperScanService, schedulerClient));
    }

    @Test
    void shouldBeAvailableOnlyWhileTheCaseIsADraft() {
        assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
        assertThat(configuredEvent.getId()).isEqualTo("deletePaperCase");
    }

    @Test
    void shouldHaveANameThatCcdWillAccept() {
        assertThat(configuredEvent.getName()).isEqualTo("Delete paper case").hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldLetOnlyTheCreatorOfThePaperCaseDeleteIt() {
        assertGrants(UserRole.CREATOR, Set.of(Permission.C, Permission.R, Permission.U, Permission.D));
        assertThat(configuredEvent.getGrants().keySet()).containsExactly(UserRole.CREATOR);
    }

    @Test
    void shouldBeOfferedOnPaperCasesOnly() {
        assertThat(configuredEvent.getShowCondition()).isEqualTo(ShowConditions.PAPER_CLAIM);
    }

    @Test
    void shouldDisposeOfTheCaseAndRemoveItsScanAndPendingExtraction() {
        // Given
        @SuppressWarnings("unchecked")
        ScheduledExecution<Object> pending = mock(ScheduledExecution.class);
        when(pending.isPicked()).thenReturn(false);
        TaskInstanceId taskId = TaskInstanceId.of(
            ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR.getTaskName(),
            String.valueOf(TEST_CASE_REFERENCE));
        when(schedulerClient.getScheduledExecution(taskId)).thenReturn(Optional.of(pending));

        // When
        SubmitResponse<State> response = callSubmitHandler(caseData(YesOrNo.YES));

        // Then
        assertThat(response.getState()).isEqualTo(State.PendingDisposal);
        verify(schedulerClient).cancel(taskId);
        verify(paperScanService).deleteScan(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldLeaveARunningExtractionToStopByItself() {
        // Given
        @SuppressWarnings("unchecked")
        ScheduledExecution<Object> running = mock(ScheduledExecution.class);
        when(running.isPicked()).thenReturn(true);
        when(schedulerClient.getScheduledExecution(org.mockito.ArgumentMatchers.any(TaskInstanceId.class)))
            .thenReturn(Optional.of(running));

        // When
        callSubmitHandler(caseData(YesOrNo.YES));

        // Then
        verify(schedulerClient, never()).cancel(org.mockito.ArgumentMatchers.any(TaskInstanceId.class));
        verify(paperScanService).deleteScan(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldChangeNothingWhenTheCaseworkerAnswersNo() {
        // When
        SubmitResponse<State> response = callSubmitHandler(caseData(YesOrNo.NO));

        // Then
        assertThat(response.getState()).isNull();
        verifyNoInteractions(paperScanService, schedulerClient);
    }

    private static PCSCase caseData(YesOrNo delete) {
        return PCSCase.builder().ttl(TTL.builder().build()).deleteDraftClaim(delete).build();
    }
}
