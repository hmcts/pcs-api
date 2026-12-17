package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventAction;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionContext;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceClient;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceProperties;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService.Progress;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanExtractionServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final UUID DOCUMENT_ID = UUID.randomUUID();
    private static final String OPERATION_LOCATION =
        "http://document-intelligence/documentModels/prebuilt-layout/analyzeResults/1";
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final Duration POLL_TIMEOUT = Duration.ofMinutes(5);

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private LetterDocumentFetcher documentFetcher;
    @Mock
    private DocumentIntelligenceClient client;
    @Mock
    private ScanFieldMapper mapper;
    @Mock
    private ScanPropertyLocationService propertyLocationService;
    @Mock
    private SystemEventExecutor systemEventExecutor;

    private ScanExtractionService underTest;

    @BeforeEach
    void setUp() {
        DocumentIntelligenceProperties properties = new DocumentIntelligenceProperties();
        properties.setModelId("prebuilt-layout");
        underTest = new ScanExtractionService(paperScanService, documentFetcher, client, properties, mapper,
                                              propertyLocationService,
                                              systemEventExecutor, Clock.fixed(NOW, ZoneOffset.UTC), POLL_TIMEOUT);
    }

    @Test
    void shouldSendTheScanAndRecordTheOperationOnTheFirstStep() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.AWAITING_EXTRACTION, null)));
        byte[] content = {1, 2, 3};
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenReturn(content);
        when(client.startAnalysis(content)).thenReturn(OPERATION_LOCATION);

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.POLL_AGAIN);
        verify(paperScanService).recordSubmitted(CASE_REFERENCE, OPERATION_LOCATION, "prebuilt-layout");
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldPollAgainWhileTheAnalysisIsRunning() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.POLL_AGAIN);
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldRecordTheExtractedFieldsAndMoveTheCaseToReviewWhenTheAnalysisSucceeds() {
        // Given
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(), List.of(), List.of());
        List<ExtractedField> fields = List.of(
            new ExtractedField(ScanField.CLAIMANT_NAME, "Claimant name", "Acme", 0.95, 1, FieldOutcome.EXTRACTED),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null));
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.succeeded(result));
        when(mapper.map(result)).thenReturn(fields);
        when(paperScanService.recordExtraction(CASE_REFERENCE, fields)).thenReturn(true);

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        SystemEventResult eventResult = runSystemEvent(State.AWAITING_SCAN_EXTRACTION);
        verify(paperScanService).recordExtraction(CASE_REFERENCE, fields);
        assertThat(eventResult.eventId()).isEqualTo("scanExtractionCompleted");
        assertThat(eventResult.state().map(Enum::name)).contains(State.AWAITING_SCAN_REVIEW.name());
        assertThat(eventResult.summary()).contains("Read 1 of 2 fields, 1 to check");
    }

    @Test
    void shouldRecordTheFailureAndStillMoveTheCaseToReviewWhenTheAnalysisFails() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.failed("InvalidContent: corrupt"));

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        SystemEventResult eventResult = runSystemEvent(State.AWAITING_SCAN_EXTRACTION);
        verify(paperScanService).recordFailure(CASE_REFERENCE, "InvalidContent: corrupt");
        assertThat(eventResult.state().map(Enum::name)).contains(State.AWAITING_SCAN_REVIEW.name());
    }

    @Test
    void shouldKeepPollingWhileTheAnalysisIsWithinItsTimeout() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshotSubmittedAt(
            NOW.minus(POLL_TIMEOUT).plusSeconds(1))));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.POLL_AGAIN);
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldGiveUpWhenTheAnalysisIsStillRunningFiveMinutesAfterItWasSubmitted() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshotSubmittedAt(
            NOW.minus(POLL_TIMEOUT))));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        runSystemEvent(State.AWAITING_SCAN_EXTRACTION);
        verify(paperScanService).recordFailure(eq(CASE_REFERENCE), anyString());
    }

    @Test
    void shouldNotChangeTheStateOfACaseThatHasAlreadyMovedOn() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.failed("late"));

        // When
        underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(runSystemEvent(State.AWAITING_SCAN_REVIEW)).isNull();
    }

    @Test
    void shouldOnlyMoveTheCaseOnWhenTheExtractionIsAlreadyRecorded() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.FAILED, OPERATION_LOCATION)));

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(client, never()).getResult(any());
        verify(paperScanService, never()).recordFailure(anyLong(), anyString());
        assertThat(runSystemEvent(State.AWAITING_SCAN_EXTRACTION).state().map(Enum::name))
            .contains(State.AWAITING_SCAN_REVIEW.name());
    }

    @Test
    void shouldLetADocumentIntelligenceErrorPropagateSoTheTaskIsRetried() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION))
            .thenThrow(new DocumentIntelligenceException("HTTP 503", true));

        // When / Then
        assertThatThrownBy(() -> underTest.advance(CASE_REFERENCE))
            .isInstanceOf(DocumentIntelligenceException.class);
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldSaveTheFailureBeforeTryingToMoveTheCaseOn() {
        // Given
        when(systemEventExecutor.execute(eq(CASE_REFERENCE), any(UUID.class), any(SystemEventAction.class)))
            .thenThrow(new IllegalStateException("CCD is down"));

        // When / Then
        assertThatThrownBy(() -> underTest.completeWithFailure(CASE_REFERENCE, "HTTP 503"))
            .isInstanceOf(IllegalStateException.class);
        verify(paperScanService).recordFailure(CASE_REFERENCE, "HTTP 503");
    }

    @Test
    void shouldFailTheExtractionWhenTheScanHasBeenRemovedFromTheCase() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(new PaperScanSnapshot(
            PaperScanStatus.AWAITING_EXTRACTION, null, null, null, null, null, null, null, List.of(), null)));

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(paperScanService).recordFailure(CASE_REFERENCE, "The scan was removed from the case");
        verifyNoInteractions(documentFetcher);
    }

    @Test
    void shouldGiveTheCaseItsPropertyLocationOnceTheScanIsRead() {
        // Given
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(), List.of(), List.of());
        List<ExtractedField> fields = List.of(ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null));
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.succeeded(result));
        when(paperScanService.recordExtraction(CASE_REFERENCE, fields)).thenReturn(true);
        when(mapper.map(result)).thenReturn(fields);

        // When
        underTest.advance(CASE_REFERENCE);

        // Then
        InOrder inOrder = inOrder(paperScanService, propertyLocationService);
        inOrder.verify(paperScanService).recordExtraction(CASE_REFERENCE, fields);
        inOrder.verify(propertyLocationService).locate(CASE_REFERENCE, fields);
    }

    @Test
    void shouldNotOverwriteAReviewedAddressWithALateResult() {
        // Given
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(), List.of(), List.of());
        List<ExtractedField> fields = List.of(ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null));
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.succeeded(result));
        when(mapper.map(result)).thenReturn(fields);
        when(paperScanService.recordExtraction(CASE_REFERENCE, fields)).thenReturn(false);

        // When
        underTest.advance(CASE_REFERENCE);

        // Then
        verifyNoInteractions(propertyLocationService);
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldNotRunTheSystemEventForAScanThatWasReviewedBeforeTheFailureWasRecorded() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.REVIEWED, OPERATION_LOCATION)));

        // When
        underTest.completeWithFailure(CASE_REFERENCE, "late");

        // Then
        verifyNoInteractions(systemEventExecutor);
    }

    @Test
    void shouldStillMoveTheCaseToReviewWhenItsPropertyLocationCannotBeWorkedOut() {
        // Given
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(), List.of(), List.of());
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.succeeded(result));
        when(mapper.map(result)).thenReturn(List.of());
        when(paperScanService.recordExtraction(anyLong(), any())).thenReturn(true);
        when(propertyLocationService.locate(anyLong(), any())).thenThrow(new IllegalStateException("no court"));

        // When
        Progress progress = underTest.advance(CASE_REFERENCE);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        assertThat(runSystemEvent(State.AWAITING_SCAN_EXTRACTION).state().map(Enum::name))
            .contains(State.AWAITING_SCAN_REVIEW.name());
    }

    @Test
    void shouldFailBeforeDownloadingTheScanWhenDocumentIntelligenceIsNotConfigured() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.AWAITING_EXTRACTION, null)));
        doThrow(new DocumentIntelligenceException("Document Intelligence is not configured in this environment", false))
            .when(client).requireConfigured();

        // When / Then
        assertThatThrownBy(() -> underTest.advance(CASE_REFERENCE))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
        verifyNoInteractions(documentFetcher);
    }

    @Test
    void shouldSayWhetherTheExtractionIsFinished() {
        // Given
        when(paperScanService.findSnapshot(CASE_REFERENCE))
            .thenReturn(Optional.of(snapshot(PaperScanStatus.REVIEWED, OPERATION_LOCATION)))
            .thenReturn(Optional.of(snapshot(PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION)));

        // When / Then
        assertThat(underTest.extractionFinished(CASE_REFERENCE)).isTrue();
        assertThat(underTest.extractionFinished(CASE_REFERENCE)).isFalse();
    }

    private SystemEventResult runSystemEvent(State currentState) {
        ArgumentCaptor<SystemEventAction> action = ArgumentCaptor.forClass(SystemEventAction.class);
        verify(systemEventExecutor).execute(eq(CASE_REFERENCE), any(UUID.class), action.capture());
        return action.getValue().execute(new SystemEventExecutionContext(
            CASE_REFERENCE, UUID.randomUUID(), "PCS", currentState.name()));
    }

    private static PaperScanSnapshot snapshot(PaperScanStatus status, String operationLocation) {
        return new PaperScanSnapshot(status, operationLocation, null, DOCUMENT_ID, "http://dm/documents/" + DOCUMENT_ID,
                                     "http://dm/documents/" + DOCUMENT_ID + "/binary", "scan.pdf", "statementsOfCase", List.of(), NOW.minusSeconds(60));
    }

    private static PaperScanSnapshot snapshotSubmittedAt(Instant submittedAt) {
        return new PaperScanSnapshot(PaperScanStatus.EXTRACTION_SUBMITTED, OPERATION_LOCATION, null, DOCUMENT_ID,
                                     "http://dm/documents/" + DOCUMENT_ID, "binary", "scan.pdf",
                                     "statementsOfCase", List.of(), submittedAt);
    }
}
