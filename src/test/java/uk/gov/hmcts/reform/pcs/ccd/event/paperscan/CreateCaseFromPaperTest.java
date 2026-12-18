package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskComponent;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskData;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CreateCaseFromPaperTest extends BaseEventTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private SchedulerClient schedulerClient;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new CreateCaseFromPaper(paperScanService, schedulerClient,
                                                  Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofSeconds(5)));
    }

    @Test
    void shouldCreateTheCaseInAwaitingScanExtraction() {
        assertThat(configuredEvent.getId()).isEqualTo("createCaseFromPaper");
        assertThat(configuredEvent.getPostState()).containsExactly(State.AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Test
    void shouldHaveANameThatCcdWillAccept() {
        assertThat(configuredEvent.getName()).isEqualTo("Create case from paper").hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldLetCaseworkersCreateTheCase() {
        assertGrants(UserRole.HEARING_CENTRE_ADMIN, Set.of(Permission.C, Permission.R, Permission.U));
        assertGrants(UserRole.HEARING_CENTRE_TEAM_LEADER, Set.of(Permission.C, Permission.R, Permission.U));
    }

    @Test
    void shouldCreateTheCaseWithTheScanOnSubmit() {
        // Given
        Document scan = scan();

        // When
        callSubmitHandler(PCSCase.builder().paperScanDocument(scan).build());

        // Then
        verify(paperScanService).createCaseWithScan(TEST_CASE_REFERENCE, scan);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldScheduleTheExtractionAfterTheCaseIsCreated() {
        // When
        callSubmitHandler(PCSCase.builder().paperScanDocument(scan()).build());

        // Then
        InOrder inOrder = inOrder(paperScanService, schedulerClient);
        inOrder.verify(paperScanService).createCaseWithScan(TEST_CASE_REFERENCE, scan());
        ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(
            SchedulableInstance.class);
        inOrder.verify(schedulerClient).scheduleIfNotExists(captor.capture());

        SchedulableInstance<?> scheduled = captor.getValue();
        assertThat(scheduled.getTaskInstance().getTaskName())
            .isEqualTo(ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR.getTaskName());
        assertThat(scheduled.getTaskInstance().getId()).isEqualTo(String.valueOf(TEST_CASE_REFERENCE));
        assertThat(((ScanExtractionTaskData) scheduled.getTaskInstance().getData()).getCaseReference())
            .isEqualTo(String.valueOf(TEST_CASE_REFERENCE));
        assertThat(scheduled.getNextExecutionTime(Instant.now())).isEqualTo(NOW.plusSeconds(5));
    }

    @Test
    void shouldStayInTheStateTheCaseWasCreatedIn() {
        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().paperScanDocument(scan()).build());

        // Then
        assertThat(response.getState()).isNull();
        assertThat(response.getConfirmationBody()).contains("Review paper claim");
    }

    private static Document scan() {
        return Document.builder()
            .url("http://dm-store/documents/6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11")
            .binaryUrl("http://dm-store/documents/6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11/binary")
            .filename("claim.pdf")
            .build();
    }
}
